package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 冰弹：冰雪女皇第二式「周身冰弹」发射的冰晶弹射物。
 * 复用原版雪球的投掷物理与 {@code ThrownItemRenderer} 渲染，外观物品为 {@link EndReverie#ICE_BOLT}。
 * 飞行时拖出雪花尾迹，命中生物造成 8 点伤害并附加 5 秒「寒冷」；命中方块或生物后碎裂成冰屑粒子。
 */
public class IceBoltEntity extends Snowball {

    public static final float DAMAGE = 8.0F;
    /** 命中附加的寒冷时长：5 秒 */
    public static final int COLD_TICKS = 100;

    public IceBoltEntity(EntityType<? extends Snowball> entityType, Level level) {
        super(entityType, level);
    }

    public IceBoltEntity(Level level, LivingEntity owner, ItemStack stack) {
        super(level, owner, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return EndReverie.ICE_BOLT.get();
    }

    /** 客户端在弹道位置生成雪花尾迹 */
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.level().addParticle(ParticleTypes.SNOWFLAKE,
                this.getX(), this.getY(), this.getZ(), 0.0D, 0.0D, 0.0D);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(ParticleTypes.SNOWFLAKE,
                    this.getX() + (this.random.nextDouble() - 0.5D) * 0.2D,
                    this.getY() + (this.random.nextDouble() - 0.5D) * 0.2D,
                    this.getZ() + (this.random.nextDouble() - 0.5D) * 0.2D,
                    0.0D, 0.0D, 0.0D);
            }
        }
    }

    /** 命中生物：8 点弹射物伤害 + 5 秒寒冷；女皇本人与她召唤的雪傀儡不受影响 */
    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        if (target instanceof IceQueenEntity) {
            return;
        }
        if (target instanceof LivingEntity living) {
            if (living.getTags().contains(IceQueenEntity.SUMMON_TAG)) {
                return;
            }
            Entity owner = this.getOwner();
            DamageSource source = owner instanceof LivingEntity livingOwner
                ? this.damageSources().mobProjectile(this, livingOwner)
                : this.damageSources().thrown(this, owner);
            if (living.hurtServer((ServerLevel) this.level(), source, DAMAGE)) {
                ColdEffect.apply(living, COLD_TICKS);
            }
        }
    }

    /** 命中后：服务端统一发送冰屑粒子与碎冰音效（屏蔽原版雪球的白色雪团粒子） */
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                this.getX(), this.getY(), this.getZ(), 8, 0.12D, 0.12D, 0.12D, 0.06D);
            server.sendParticles(ParticleTypes.SNOWFLAKE,
                this.getX(), this.getY(), this.getZ(), 10, 0.18D, 0.18D, 0.18D, 0.03D);
            server.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 0.45F, 1.7F);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        // 原版雪球用事件 3 生成白色雪团粒子，这里交给服务端粒子统一表现，避免两种颜色混杂
        if (id == 3) {
            return;
        }
        super.handleEntityEvent(id);
    }
}
