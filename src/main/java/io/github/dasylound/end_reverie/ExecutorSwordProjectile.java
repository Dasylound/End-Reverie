package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 代行者之剑的投掷体（仿三叉戟 ThrownTrident）：
 * 受重力飞行，命中生物造成 9 点伤害并坠落，命中方块后插在原地；
 * 落地/插住后走上去即可拾回（可拾回状态不会自然消失），拾回的是带原耐久与组件的一把代行者之剑。
 */
public class ExecutorSwordProjectile extends AbstractArrow {

    private static final double HIT_DAMAGE = 9.0D;
    private static final DustParticleOptions TRAIL_DUST = new DustParticleOptions(0xDCE8FF, 0.9F);

    private boolean dealtDamage;
    private int spinTicks;

    public ExecutorSwordProjectile(EntityType<? extends ExecutorSwordProjectile> type, Level level) {
        super(type, level);
        this.pickup = Pickup.ALLOWED;
    }

    public ExecutorSwordProjectile(EntityType<? extends ExecutorSwordProjectile> type,
                                   LivingEntity owner, Level level, ItemStack pickupStack) {
        super(type, owner, level, pickupStack, null);
        this.pickup = Pickup.ALLOWED;
        this.setBaseDamage(HIT_DAMAGE);
    }

    /** 由物品决定能否拾回：生存模式 ALLOWED，创造模式 CREATIVE_ONLY。 */
    public void setPickupMode(Pickup mode) {
        this.pickup = mode;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(EndReverie.EXECUTOR_SWORD.get());
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    /** 是否已插在方块中（渲染器据此停止自转）。 */
    public boolean isStuck() {
        return this.isInGround();
    }

    /** 飞行中累计的自旋 tick 数（插住后冻结）。 */
    public int getSpinTicks() {
        return this.spinTicks;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.isAlive()) return;
        if (this.isInGround()) return;
        this.spinTicks++;
        if (this.level() instanceof ServerLevel serverLevel) {
            Vec3 pos = this.position();
            serverLevel.sendParticles(TRAIL_DUST, pos.x, pos.y, pos.z, 2, 0.05D, 0.05D, 0.05D, 0.0D);
            serverLevel.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
    }

    @Override
    protected EntityHitResult findHitEntity(Vec3 start, Vec3 end) {
        // 仿三叉戟：命中过一次后不再命中其他生物，减速落地供拾回
        return this.dealtDamage ? null : super.findHitEntity(start, end);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();
        if (target == owner || !target.isAlive()) return;
        this.dealtDamage = true;
        if (this.level() instanceof ServerLevel serverLevel) {
            target.invulnerableTime = 0;
            boolean hurt = target.hurtServer(serverLevel,
                serverLevel.damageSources().thrown(this, owner), (float) HIT_DAMAGE);
            if (hurt) {
                serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.9F, 1.15F);
                spawnBurst(serverLevel, target.getBoundingBox().getCenter());
            }
        }
        // 仿三叉戟命中后的减速：几乎丢掉水平速度，随后受重力落到地面等待拾回
        this.setDeltaMovement(this.getDeltaMovement().multiply(0.02D, 0.2D, 0.02D));
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.level() instanceof ServerLevel serverLevel) {
            spawnBurst(serverLevel, this.position());
        }
    }

    @Override
    protected void tickDespawn() {
        // 仿三叉戟：可拾回的飞剑不会因落地时间过久而消失
        if (this.pickup == Pickup.ALLOWED) return;
        super.tickDespawn();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("DealtDamage", this.dealtDamage);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.dealtDamage = input.getBooleanOr("DealtDamage", false);
    }

    private static void spawnBurst(ServerLevel level, Vec3 pos) {
        for (int i = 0; i < 10; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double speed = 0.08D + level.getRandom().nextDouble() * 0.25D;
            level.addParticle(ParticleTypes.END_ROD,
                pos.x, pos.y, pos.z,
                Math.cos(angle) * speed, (level.getRandom().nextDouble() - 0.4D) * 0.25D, Math.sin(angle) * speed);
        }
    }
}
