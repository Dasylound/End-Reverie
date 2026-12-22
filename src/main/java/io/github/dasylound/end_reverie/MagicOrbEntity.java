package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import it.unimi.dsi.fastutil.doubles.DoubleDoubleImmutablePair;

/**
 * 魔法球：高级吸血鬼第三式「蓄力投掷」发射的黑色雪球弹射物。
 * 复用原版 {@link Snowball} 的投掷物理与 {@code ThrownItemRenderer} 渲染，
 * 物品为黑色雪球 {@link EndReverie#MAGIC_ORB}，飞行/命中时附着紫色粒子特效。
 * 命中生物造成 5 点魔法伤害并施加击退（1.2）。
 */
public class MagicOrbEntity extends Snowball {

    /** 紫色魔法粒子尾迹 */
    private static final DustParticleOptions PURPLE_DUST = new DustParticleOptions(0xAA33FF, 1.0F);
    private static final float DAMAGE = 5.0F;
    private static final double KNOCKBACK = 1.2D;

    public MagicOrbEntity(EntityType<? extends Snowball> entityType, Level level) {
        super(entityType, level);
    }

    public MagicOrbEntity(Level level, LivingEntity owner, ItemStack stack) {
        super(level, owner, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return EndReverie.MAGIC_ORB.get();
    }

    /** 每 tick 在弹射物位置生成紫色粒子尾迹（客户端与服务端均可，服务端同步给客户端） */
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.level().addParticle(PURPLE_DUST,
                this.getX(), this.getY(), this.getZ(), 0.0D, 0.0D, 0.0D);
            if (this.tickCount % 3 == 0) {
                this.level().addParticle(ParticleTypes.PORTAL,
                    this.getX(), this.getY(), this.getZ(), 0.0D, 0.0D, 0.0D);
            }
        }
    }

    /** 命中生物：5 点魔法伤害 + 击退 */
    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();
        if (owner instanceof AdvancedVampireEntity vampire && vampire.isBoundPlayer(target)) {
            return;
        }
        if (target instanceof LivingEntity living) {
            DoubleDoubleImmutablePair knockbackDir = this.calculateHorizontalHurtKnockbackDirection(
                living, this.damageSources().indirectMagic(this, owner));
            target.hurt(this.damageSources().indirectMagic(this, owner), DAMAGE);
            living.knockback(KNOCKBACK, knockbackDir.leftDouble(), knockbackDir.rightDouble());
        } else {
            target.hurt(this.damageSources().indirectMagic(this, owner), DAMAGE);
        }
    }

    /** 命中时爆出紫色粒子并消失 */
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide()) {
            for (int i = 0; i < 10; i++) {
                this.level().addParticle(PURPLE_DUST,
                    this.getX(), this.getY(), this.getZ(),
                    (this.random.nextDouble() - 0.5D) * 0.3D,
                    this.random.nextDouble() * 0.3D,
                    (this.random.nextDouble() - 0.5D) * 0.3D);
            }
        }
    }
}
