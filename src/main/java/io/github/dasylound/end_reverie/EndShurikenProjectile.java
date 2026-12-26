package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 末影手里剑投掷体：锁定发射瞬间的速度，每 tick 重设，
 * 完全无空气阻力与重力下坠，沿准星直线飞行；命中时造成 4 点伤害、
 * 将目标抬升至离原地 10 格高并附加 1 秒「重力」效果。
 */
public class EndShurikenProjectile extends ThrowableItemProjectile {

    private static final double HIT_DAMAGE = 4.0D;
    private static final int GRAVITY_TICKS = 20;      // 1 秒
    private static final int LIFT_BLOCKS = 10;        // 抬升 10 格
    private static final int MAX_LIFE = 100;          // 5 秒未命中则消散

    private Vec3 flightVelocity;
    private int life;

    public EndShurikenProjectile(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public EndShurikenProjectile(EntityType<? extends ThrowableItemProjectile> type,
                                 LivingEntity owner, Level level) {
        super(type, owner, level, new ItemStack(EndReverie.END_SHURIKEN.get()));
    }

    @Override
    protected Item getDefaultItem() {
        return EndReverie.END_SHURIKEN.get();
    }

    /** 记录直线速度并关闭重力，此后每 tick 维持同一速度矢量。 */
    public void launchStraight() {
        this.setNoGravity(true);
        this.flightVelocity = this.getDeltaMovement();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0D;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.isAlive()) return;

        // 抵消 ThrowableProjectile 的空气阻力/重力，保持严格直线
        if (this.flightVelocity != null) {
            this.setDeltaMovement(this.flightVelocity);
        }
        spawnTrail();
        if (++this.life >= MAX_LIFE || this.getY() <= this.level().getMinY() + 1) {
            this.discard();
        }
    }

    /** 紫色末影粒子拖尾；服务端同步广播给附近玩家。 */
    private void spawnTrail() {
        Vec3 pos = this.position();
        if (this.level().isClientSide()) {
            for (int i = 0; i < 2; i++) {
                this.level().addParticle(ParticleTypes.PORTAL,
                    pos.x + (this.level().getRandom().nextDouble() - 0.5D) * 0.18D,
                    pos.y + (this.level().getRandom().nextDouble() - 0.5D) * 0.18D,
                    pos.z + (this.level().getRandom().nextDouble() - 0.5D) * 0.18D,
                    0.0D, 0.02D, 0.0D);
            }
        } else if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y, pos.z, 2,
                0.12D, 0.12D, 0.12D, 0.01D);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            this.discard();
            return;
        }
        if (target != this.getOwner() && target.isAlive()) {
            target.hurtServer(serverLevel,
                serverLevel.damageSources().thrown(this, this.getOwner()), (float) HIT_DAMAGE);
            if (target instanceof LivingEntity living && living.isAlive()) {
                liftAndWeigh(serverLevel, living);
            }
            spawnBurst(serverLevel, target.getBoundingBox().getCenter());
        }
        this.discard();
    }

    @Override
    protected void onHitBlock(net.minecraft.world.phys.BlockHitResult result) {
        if (this.level() instanceof ServerLevel serverLevel) {
            spawnBurst(serverLevel, result.getLocation());
        }
        this.discard();
    }

    /** 抬升 10 格（优先找不卡墙的落脚点），并施加 1 秒「重力」效果。 */
    private void liftAndWeigh(ServerLevel level, LivingEntity target) {
        BlockPos dest = findSafeLiftPos(level, target.blockPosition());
        target.teleportTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D);
        target.addEffect(new MobEffectInstance(EndReverie.GRAVITY.getHolder().orElseThrow(),
            GRAVITY_TICKS, 0, false, true));
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.1F);
    }

    /** 以目标脚底为基准上移 10 格，若头顶被方块占则小范围搜索可容纳身体的落点。 */
    private static BlockPos findSafeLiftPos(ServerLevel level, BlockPos feet) {
        for (int extra = 0; extra <= 4; extra++) {
            int y = feet.getY() + LIFT_BLOCKS + extra;
            for (int dx = 0; dx <= 2; dx++) {
                for (int dz = 0; dz <= 2; dz++) {
                    for (int sx : dx == 0 ? new int[]{0} : new int[]{-dx, dx}) {
                        for (int sz : dz == 0 ? new int[]{0} : new int[]{-dz, dz}) {
                            BlockPos p = new BlockPos(feet.getX() + sx, y, feet.getZ() + sz);
                            if (isBodyClear(level, p, 2)) return p;
                        }
                    }
                }
            }
        }
        return feet.offset(0, LIFT_BLOCKS, 0);
    }

    private static boolean isBodyClear(ServerLevel level, BlockPos feet, int height) {
        for (int h = 0; h < height; h++) {
            BlockState state = level.getBlockState(feet.offset(0, h, 0));
            if (state.isSolid() || state.liquid()) return false;
        }
        return true;
    }

    private static void spawnBurst(ServerLevel level, Vec3 pos) {
        for (int i = 0; i < 16; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double speed = 0.10D + level.getRandom().nextDouble() * 0.35D;
            level.addParticle(ParticleTypes.PORTAL,
                pos.x, pos.y, pos.z,
                Math.cos(angle) * speed, (level.getRandom().nextDouble() - 0.3D) * 0.35D,
                Math.sin(angle) * speed);
        }
    }
}
