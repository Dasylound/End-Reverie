package io.github.dasylound.end_reverie;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 蟾宫望月夺云的钩锁箭：沿准星直线飞行，最大 50 格，无下坠。
 * 命中方块/实体后把使用者拉至命中位置并钉在墙上（由 MoonBowEvents 维持固定），
 * 再次左键取消固定。
 */
public class MoonHookProjectile extends ThrowableItemProjectile {

    public static final double MAX_RANGE = 50.0D;

    private Vec3 origin;
    private Vec3 flightVelocity;

    public MoonHookProjectile(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
    }

    public MoonHookProjectile(EntityType<? extends ThrowableItemProjectile> type,
                              LivingEntity owner, Level level) {
        super(type, owner, level, new ItemStack(Items.ARROW));
    }

    @Override
    protected Item getDefaultItem() {
        return Items.ARROW;
    }

    /** 锁定直线速度并关闭重力。 */
    public void launchStraight() {
        this.setNoGravity(true);
        this.origin = this.position();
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
        if (this.flightVelocity != null) {
            this.setDeltaMovement(this.flightVelocity);
        }
        spawnTrail();
        if (origin != null && this.position().distanceToSqr(origin) >= MAX_RANGE * MAX_RANGE) {
            this.discard();
        }
    }

    /** 玉白色（淡青金）末影粒子拖尾。 */
    private void spawnTrail() {
        Vec3 pos = this.position();
        if (this.level().isClientSide()) {
            this.level().addParticle(ParticleTypes.END_ROD,
                pos.x, pos.y, pos.z, 0.0D, 0.02D, 0.0D);
        } else if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 2,
                0.08D, 0.08D, 0.08D, 0.01D);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (this.level() instanceof ServerLevel serverLevel) {
            Entity owner = this.getOwner();
            if (owner instanceof Player player && player.isAlive()) {
                Vec3 hit = result.getLocation();
                Vec3 anchor = findSafeAnchor(serverLevel, hit, result.getDirection(), player);
                MoonBowEvents.pinPlayer(serverLevel, player, anchor);
                burst(serverLevel, hit);
            }
        }
        this.discard();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (result.getEntity() == this.getOwner()) {
            this.discard();
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            Entity owner = this.getOwner();
            if (owner instanceof Player player && player.isAlive()) {
                Vec3 hit = result.getEntity().position();
                Vec3 anchor = findSafeAnchor(serverLevel, hit, Direction.UP, player);
                MoonBowEvents.pinPlayer(serverLevel, player, anchor);
                burst(serverLevel, hit);
            }
        }
        this.discard();
    }

    /** 在命中面外侧寻找不卡墙的落脚点（脚底坐标），优先贴近命中点。 */
    private static Vec3 findSafeAnchor(ServerLevel level, Vec3 hit, Direction dir, Player player) {
        Vec3 outward = hit.add(dir.getStepX() * 0.8D, dir.getStepY() * 0.8D, dir.getStepZ() * 0.8D);
        double[] yOffsets = {-0.9D, -0.6D, -0.3D, 0.0D, 0.3D, 0.6D, 1.0D, -1.3D, 1.5D};
        double[] xs = {0.0D, 0.45D, -0.45D};
        double[] zs = {0.0D, 0.45D, -0.45D};
        for (double dy : yOffsets) {
            for (double dx : xs) {
                for (double dz : zs) {
                    Vec3 feet = new Vec3(outward.x + dx, hit.y + dy, outward.z + dz);
                    AABB box = player.getBoundingBox().move(feet.subtract(player.position()));
                    if (level.noCollision(box)) return feet;
                }
            }
        }
        return outward;
    }

    private static void burst(ServerLevel level, Vec3 pos) {
        for (int i = 0; i < 16; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double speed = 0.12D + level.getRandom().nextDouble() * 0.32D;
            level.addParticle(ParticleTypes.END_ROD,
                pos.x, pos.y, pos.z,
                Math.cos(angle) * speed, (level.getRandom().nextDouble() - 0.3D) * 0.35D,
                Math.sin(angle) * speed);
        }
        level.playSound(null, pos.x, pos.y, pos.z,
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 1.3F);
    }
}
