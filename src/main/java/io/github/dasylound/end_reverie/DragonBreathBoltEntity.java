package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 龙息弹：无抛物线、沿准星径直飞行的龙息玉瓶弹。
 * 命中敌人直接造成 10 点龙息伤害并触发强化态的 10×10 杂乱岩浆块爆发；
 * 无论命中实体、方块还是飞行到最大距离，都在落点升腾 10 秒 4×4 龙息。
 */
public class DragonBreathBoltEntity extends ThrowableItemProjectile {

    public static final double STRAIGHT_SPEED = 1.25D;
    public static final int MAX_LIFE_TICKS = 64;
    public static final float DIRECT_HIT_DAMAGE = 10.0F;

    private Vec3 flightVelocity;
    private int life = 0;
    private boolean detonated = false;

    public DragonBreathBoltEntity(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public DragonBreathBoltEntity(EntityType<? extends ThrowableItemProjectile> type,
                                  LivingEntity owner, Level level) {
        super(type, owner, level, new ItemStack(Items.DRAGON_BREATH));
    }

    @Override
    protected Item getDefaultItem() {
        return Items.DRAGON_BREATH;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0D;
    }

    /** 锁定发射瞬间的速度并关闭重力，之后每 tick 重设以消除阻力与下坠。 */
    public void launchStraight() {
        this.setNoGravity(true);
        this.flightVelocity = this.getDeltaMovement();
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.isAlive() || this.detonated) return;
        if (this.flightVelocity != null) {
            this.setDeltaMovement(this.flightVelocity);
        }
        spawnTrail();
        if (++this.life >= MAX_LIFE_TICKS || this.getY() <= this.level().getMinY() + 1) {
            detonate(this.position(), null);
        }
    }

    private void spawnTrail() {
        Vec3 pos = this.position();
        if (this.level().isClientSide()) {
            for (int i = 0; i < 3; i++) {
                this.level().addParticle(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                    pos.x + (this.level().getRandom().nextDouble() - 0.5D) * 0.25D,
                    pos.y + (this.level().getRandom().nextDouble() - 0.5D) * 0.25D,
                    pos.z + (this.level().getRandom().nextDouble() - 0.5D) * 0.25D,
                    0.0D, 0.01D, 0.0D);
            }
        } else if (this.level() instanceof ServerLevel server) {
            server.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                pos.x, pos.y, pos.z, 3, 0.18D, 0.18D, 0.18D, 0.008D);
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (target == this.getOwner()) return false;
        Entity owner = this.getOwner();
        if (owner != null && target instanceof LivingEntity living
            && TwinTerrorEvents.isFriendlyTo(owner.getUUID(), living)) return false;
        return super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.detonated) return;
        Entity target = result.getEntity();
        Vec3 hitPos = result.getLocation();
        if (this.level() instanceof ServerLevel server && target instanceof LivingEntity living
            && target.isAlive() && canHitEntity(target)) {
            TwinTerrorEvents.onBoltDirectHit(server, living, this.getOwner());
        }
        detonate(hitPos, target instanceof LivingEntity living ? living : null);
    }

    @Override
    protected void onHitBlock(net.minecraft.world.phys.BlockHitResult result) {
        if (this.detonated) return;
        detonate(result.getLocation(), null);
    }

    /** 在落点升腾 4×4、持续 10 秒的龙息，并播放龙息爆散声。 */
    private void detonate(Vec3 pos, LivingEntity directTarget) {
        if (this.detonated) return;
        this.detonated = true;
        if (this.level() instanceof ServerLevel server) {
            TwinTerrorEvents.spawnDragonBreathZone(server, pos, this.getOwner(), directTarget);
            server.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.PLAYERS, 0.9F, 0.9F);
            server.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                pos.x, pos.y, pos.z, 36, 1.4D, 0.6D, 1.4D, 0.02D);
        }
        this.discard();
    }
}
