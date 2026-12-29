package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 终焉末地权杖的末影珍珠：抛物线飞行，命中后把持有者无伤瞬移到落点，
 * 并在「瞬移前的原地」留下一名蓝色眼睛的末影仆从。
 */
public class EndermanStaffPearlEntity extends ThrowableItemProjectile {

    private final Vec3 originPosition;
    private int age;
    private boolean done;

    public EndermanStaffPearlEntity(EntityType<? extends ThrowableItemProjectile> type, Level level) {
        super(type, level);
        this.originPosition = this.position();
    }

    public EndermanStaffPearlEntity(EntityType<? extends ThrowableItemProjectile> type,
                                    LivingEntity owner, Level level, ItemStack stack) {
        super(type, owner, level, stack);
        this.originPosition = owner.position();
    }

    @Override
    protected Item getDefaultItem() {
        return Items.ENDER_PEARL;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        land();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        land();
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.isAlive() || this.done) return;
        if (++age >= 60) land();
        if (this.level().isClientSide()) {
            this.level().addParticle(ParticleTypes.PORTAL,
                this.getX(), this.getY(), this.getZ(),
                (this.level().getRandom().nextDouble() - 0.5D) * 0.3D,
                (this.level().getRandom().nextDouble() - 0.5D) * 0.3D,
                (this.level().getRandom().nextDouble() - 0.5D) * 0.3D);
        }
    }

    private void land() {
        if (this.done) return;
        this.done = true;
        Entity owner = this.getOwner();
        if (this.level() instanceof ServerLevel serverLevel && owner instanceof ServerPlayer player) {
            Vec3 dest = this.position();
            // 落点若嵌在方块内，向上抬到最近安全高度；全程不调用 hurt，绝不扣血
            int y = (int) Math.floor(dest.y);
            while (y < serverLevel.getMaxY() - 2
                && !serverLevel.getBlockState(new net.minecraft.core.BlockPos((int) Math.floor(dest.x), y, (int) Math.floor(dest.z))).isAir()) {
                y++;
            }
            double destY = Math.max(dest.y, y + 0.15D);
            player.connection.teleport(dest.x, destY, dest.z, player.getYRot(), player.getXRot());

            // 在瞬移前的「原地」留下末影仆从
            EndermanStaffEvents.spawnServant(serverLevel, this.originPosition, player, false);

            serverLevel.sendParticles(ParticleTypes.PORTAL,
                dest.x, destY, dest.z, 32, 0.6D, 0.6D, 0.6D, 0.1D);
            serverLevel.playSound(null, dest.x, destY, dest.z,
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        this.discard();
    }
}
