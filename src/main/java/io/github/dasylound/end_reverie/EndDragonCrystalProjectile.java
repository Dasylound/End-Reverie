package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 终焉龙晶投掷体：抛出后沿抛物线飞行，撞地/撞实体不消散而是就地停住，
 * 无论在空中还是落地，满 3 秒即引爆 EndDragonCrystalBlast。
 */
public class EndDragonCrystalProjectile extends ThrowableItemProjectile {

    private int age;

    public EndDragonCrystalProjectile(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public EndDragonCrystalProjectile(EntityType<? extends ThrowableItemProjectile> type,
                                      LivingEntity owner, Level level, ItemStack stack) {
        super(type, owner, level, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return EndReverie.END_DRAGON_CRYSTAL.get();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        stopInPlace();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        stopInPlace();
    }

    private void stopInPlace() {
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.isAlive()) return;

        spawnTrail();
        if (++age >= EndDragonCrystalSpec.FUSE_TICKS) {
            if (this.level() instanceof ServerLevel serverLevel) {
                Entity owner = this.getOwner();
                EndDragonCrystalBlast.detonate(serverLevel, this.position(), this, owner);
            }
            this.discard();
        }
    }

    /** 引信期紫黑水晶粒子，越接近引爆越密集。 */
    private void spawnTrail() {
        double progress = Math.min(1.0D, age / (double) EndDragonCrystalSpec.FUSE_TICKS);
        int count = 2 + (int) (progress * 5.0D);
        Vec3 pos = this.position();
        if (this.level().isClientSide()) {
            for (int i = 0; i < count; i++) {
                this.level().addParticle(i % 2 == 0 ? ParticleTypes.PORTAL : ParticleTypes.END_ROD,
                    pos.x + (this.level().getRandom().nextDouble() - 0.5D) * 0.4D,
                    pos.y + (this.level().getRandom().nextDouble() - 0.5D) * 0.4D,
                    pos.z + (this.level().getRandom().nextDouble() - 0.5D) * 0.4D,
                    0.0D, 0.03D, 0.0D);
            }
        } else if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y, pos.z, count,
                0.25D, 0.25D, 0.25D, 0.02D);
        }
    }
}
