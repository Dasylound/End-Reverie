package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Optional;

/**
 * 图洛美罗口部喷射的有毒墨汁弹（参考龙息火球）。
 * 飞行途中拖出放大的墨鱼墨汁粒子（SQUID_INK + 大号黑色尘粒），命中或到期后
 * 在海上留下持续堆积的墨汁云：遮蔽玩家视线并施加中毒、失明与墨缚。
 */
public class TulomeroInkEntity extends Projectile implements ItemSupplier {

    public static final String INK_CLOUD_TAG = "end_reverie:tulomero_ink";
    private static final DustParticleOptions INK_DUST = new DustParticleOptions(0x07070E, 2.2F);
    private static final int MAX_LIFE = 120;

    private int life = 0;

    public TulomeroInkEntity(EntityType<? extends Projectile> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        // 墨汁弹无需同步数据
    }

    @Override
    public ItemStack getItem() {
        return new ItemStack(EndReverie.INK_STONE_ITEM.get());
    }

    public TulomeroInkEntity(Level level, LivingEntity owner, double x, double y, double z,
                             double dx, double dy, double dz) {
        this(EndReverie.TULOMERO_INK.get(), level);
        this.setOwner(owner);
        this.setPos(x, y, z);
        this.shoot(dx, dy, dz, 0.85F, 0.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level() instanceof ServerLevel serverLevel) {
            // 放大版墨鱼墨汁尾迹：墨鱼墨汁粒子 + 大号黑色墨滴
            serverLevel.sendParticles(ParticleTypes.SQUID_INK,
                this.getX(), this.getY(), this.getZ(), 3, 0.35D, 0.35D, 0.35D, 0.01D);
            serverLevel.sendParticles(INK_DUST,
                this.getX(), this.getY(), this.getZ(), 2, 0.25D, 0.25D, 0.25D, 0.0D);
        }
        if (++this.life >= MAX_LIFE || this.getY() <= this.level().getMinY() + 1) {
            this.burst();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        this.burst();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        this.burst();
    }

    /** 爆开：对落点周围范围内所有猎物造成伤害与状态，并留下持续堆积的墨汁云（参考龙息 AreaEffectCloud） */
    private void burst() {
        if (this.level().isClientSide()) return;
        ServerLevel serverLevel = (ServerLevel) this.level();
        double splashRadius = 4.5D;
        var source = this.getOwner() instanceof LivingEntity shooter
            ? this.level().damageSources().mobAttack(shooter)
            : this.level().damageSources().generic();
        net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(
            this.getX() - splashRadius, this.getY() - splashRadius, this.getZ() - splashRadius,
            this.getX() + splashRadius, this.getY() + splashRadius, this.getZ() + splashRadius);
        for (LivingEntity living : serverLevel.getEntitiesOfClass(LivingEntity.class, area)) {
            if (living == this.getOwner() || !living.isAlive()) continue;
            if (this.getOwner() instanceof TulomeroEntity tulomero && !tulomero.canPreyOn(living)) continue;
            if (living.position().distanceToSqr(this.position()) > splashRadius * splashRadius + 1.0D) continue;
            living.hurt(source, 10.0F);
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 0));
            living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
            living.addEffect(new MobEffectInstance(VampireEffects.INK_SLOW.getHolder().orElseThrow(), 200, 0));
        }
        AreaEffectCloud cloud = new AreaEffectCloud(serverLevel, this.getX(), this.getY(), this.getZ());
        cloud.addTag(INK_CLOUD_TAG);
        cloud.setRadius(4.5F);
        cloud.setRadiusPerTick(0.012F);
        cloud.setDuration(260);          // 13 秒，可多团叠加形成墨幕
        cloud.setWaitTime(4);
        cloud.setCustomParticle(ParticleTypes.SQUID_INK);
        cloud.setPotionContents(new PotionContents(Optional.empty(), Optional.of(0x07070E), List.of(
            new MobEffectInstance(MobEffects.POISON, 160, 0),
            new MobEffectInstance(MobEffects.BLINDNESS, 100, 0),
            new MobEffectInstance(VampireEffects.INK_SLOW.getHolder().orElseThrow(), 200, 0)
        ), Optional.empty()));
        if (this.getOwner() instanceof LivingEntity living) {
            cloud.setOwner(living);
        }
        serverLevel.addFreshEntity(cloud);
        spawnInkPlume(serverLevel, this.getX(), this.getY(), this.getZ(), 5.0D, 42);
        this.discard();
    }

    /** 在指定位置堆积大团墨鱼墨汁粒子，遮蔽视线 */
    public static void spawnInkPlume(ServerLevel level, double x, double y, double z, double radius, int count) {
        level.sendParticles(ParticleTypes.SQUID_INK, x, y, z, count,
            radius, radius * 0.55D, radius, 0.02D);
        level.sendParticles(INK_DUST, x, y, z, Math.max(6, count / 3),
            radius * 0.8D, radius * 0.45D, radius * 0.8D, 0.0D);
    }
}
