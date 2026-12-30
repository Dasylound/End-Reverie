package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 「恸哭吧，霜天中的小世界。」左键技能生成的下落雪方块。
 *
 * <p>服务端每 tick 受重力下落并检测触碰到的生物：命中敌人造成一次伤害后雪块消失；
 * 碰到地面/方块也会直接消散，不会在世界里留下雪方块。客户端用雪方块物品模型渲染
 * （{@code ThrownItemRenderer} + {@link ItemSupplier}）。
 */
public class SnowCrushEntity extends Entity implements ItemSupplier {
    private static final ItemStack SNOW_BLOCK = new ItemStack(Blocks.SNOW_BLOCK);
    private static final int MAX_LIFE = 80;

    private float damage = 4.0F;
    private @Nullable EntityReference<LivingEntity> owner;
    private int life;

    public SnowCrushEntity(EntityType<? extends SnowCrushEntity> entityType, Level level) {
        super(entityType, level);
    }

    public SnowCrushEntity(Level level, double x, double y, double z, float damage, LivingEntity owner) {
        this(EndReverie.SNOW_CRUSH.get(), level);
        this.setPos(x, y, z);
        this.damage = damage;
        this.owner = EntityReference.of(owner);
        this.setDeltaMovement(0.0D, -0.35D, 0.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public ItemStack getItem() {
        return SNOW_BLOCK;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.damage = input.getFloatOr("Damage", 4.0F);
        this.owner = EntityReference.read(input, "Owner");
        this.life = input.getIntOr("Life", 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putFloat("Damage", this.damage);
        EntityReference.store(this.owner, output, "Owner");
        output.putInt("Life", this.life);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        ServerLevel level = (ServerLevel) this.level();
        if (++this.life > MAX_LIFE) {
            this.discard();
            return;
        }
        Vec3 mv = this.getDeltaMovement();
        this.setDeltaMovement(mv.x, Math.max(-0.8D, mv.y - 0.05D), mv.z);
        this.move(MoverType.SELF, this.getDeltaMovement());

        LivingEntity owner = this.owner == null ? null : EntityReference.getLivingEntity(this.owner, level);
        DamageSource source = owner != null
            ? WeepingFrostCombat.frostDamage(level, owner) : level.damageSources().magic();
        boolean hit = false;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(0.15D, 0.05D, 0.15D),
                e -> e.isAlive() && !e.isSpectator() && e != owner
                    && (owner == null || !owner.isAlliedTo(e))
                    && !(e instanceof Player p && p.isCreative()))) {
            // 多块落雪可能同一 tick 命中同一目标：清掉受击无敌帧，保证每块雪各自结算
            e.invulnerableTime = 0;
            e.hurtServer(level, source, this.damage);
            hit = true;
        }
        if (hit) {
            this.burst(level);
            this.discard();
            return;
        }
        if (this.onGround() || this.verticalCollision || this.horizontalCollision) {
            this.burst(level);
            this.discard();
        }
    }

    private void burst(ServerLevel level) {
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.3D, this.getZ(),
            12, 0.45D, 0.3D, 0.45D, 0.05D);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.SNOW_BREAK, SoundSource.PLAYERS, 0.8F, 1.2F);
    }
}
