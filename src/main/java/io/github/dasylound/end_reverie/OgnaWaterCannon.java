package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 海龙欧格娜·古希法路莎吐出的有毒水炮：放大 12 倍的雪球（ThrownItemRenderer 12.0F，体积为之前 4 倍版的 3 倍）。
 * 命中实体或方块时爆炸，对落点周围所有非海洋生物（不含溺尸）造成 32 点伤害与中毒，并冲毁附近方块。
 */
public class OgnaWaterCannon extends ThrowableItemProjectile {

    private static final DustParticleOptions TOXIC_WATER = new DustParticleOptions(0x38A8C8, 2.0F);
    private static final double BLAST_RADIUS = 8.0D;
    private static final int MAX_LIFE = 140;

    private int life = 0;

    public OgnaWaterCannon(EntityType<? extends ThrowableItemProjectile> entityType, Level level) {
        super(entityType, level);
    }

    public OgnaWaterCannon(Level level, LivingEntity owner, Vec3 direction) {
        this(EndReverie.OGNA_WATER_CANNON.get(), level);
        this.setOwner(owner);
        this.setPos(owner.getX() + direction.x * 8.0D, owner.getY() + 12.0D, owner.getZ() + direction.z * 8.0D);
        this.shoot(direction.x, direction.y, direction.z, 1.35F, 0.0F);
    }

    @Override
    protected Item getDefaultItem() {
        return EndReverie.OGNA_WATER_CANNON_ITEM.get();
    }

    @Override
    public void tick() {
        super.tick();
        // 清场进入平静态后，仍在飞行的水炮提前消散，不再产生无意义爆炸
        if (this.getOwner() instanceof OgnaEntity ogna && !ogna.isCombatActive() && !this.level().isClientSide()) {
            this.discard();
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY(), this.getZ(), 2,
                0.35D, 0.35D, 0.35D, 0.02D);
            serverLevel.sendParticles(TOXIC_WATER, this.getX(), this.getY(), this.getZ(), 2,
                0.30D, 0.30D, 0.30D, 0.0D);
        }
        if (++this.life >= MAX_LIFE || this.getY() <= this.level().getMinY() + 1) {
            this.explode(null);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        // 溺尸不是海龙目标：不触发直击伤害，也不爆炸
        if (result.getEntity().getType() == EntityType.DROWNED) {
            this.discard();
            return;
        }
        // 海洋庇佑且未被激怒的玩家同样不受水炮影响
        if (result.getEntity() instanceof net.minecraft.world.entity.player.Player player
            && OceanPactEvents.isProtected(player,
                this.getOwner() instanceof LivingEntity owner ? owner : null)) {
            this.discard();
            return;
        }
        super.onHitEntity(result);
        this.explode(result.getEntity());
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        this.explode(null);
    }

    private void explode(Entity directHit) {
        if (this.level().isClientSide()) return;
        ServerLevel serverLevel = (ServerLevel) this.level();
        Vec3 center = this.position();
        var source = this.getOwner() instanceof LivingEntity shooter
            ? this.level().damageSources().mobAttack(shooter)
            : this.level().damageSources().generic();

        AABB area = new AABB(center.x - BLAST_RADIUS, center.y - BLAST_RADIUS, center.z - BLAST_RADIUS,
            center.x + BLAST_RADIUS, center.y + BLAST_RADIUS, center.z + BLAST_RADIUS);
        for (LivingEntity living : serverLevel.getEntitiesOfClass(LivingEntity.class, area)) {
            if (living == this.getOwner() || !living.isAlive()) continue;
            if (living.getType() == EndReverie.OGNA.get()) continue;
            if (living.getType() == EntityType.DROWNED) continue;
            // 创造 / 旁观玩家不受海龙敌意（与 OgnaEntity.isPreyType 一致）
            if (living instanceof net.minecraft.world.entity.player.Player player
                && (player.isCreative() || player.isSpectator()
                    || OceanPactEvents.isProtected(player,
                        this.getOwner() instanceof LivingEntity owner ? owner : null))) continue;
            // 海怪图洛美罗与海龙互为敌对，水炮同样可命中
            if (living.getType() != EndReverie.TULOMERO.get()
                && living.getType().is(EntityTypeTags.AQUATIC)) continue;
            if (living.getBoundingBox().distanceToSqr(center) > BLAST_RADIUS * BLAST_RADIUS + 1.0D) continue;
            living.hurt(source, 32.0F);
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 0));
            if (living == directHit) {
                living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
            }
        }

        // 爆炸冲毁落点附近方块（保留基岩/屏障/命令与结构方块）
        BlockPos bp = BlockPos.containing(center);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx * dx + dy * dy + dz * dz > 11) continue;
                    BlockPos p = bp.offset(dx, dy, dz);
                    if (OgnaEntity.isIndestructible(serverLevel, p)) continue;
                    var state = serverLevel.getBlockState(p);
                    if (state.isAir() || state.is(Blocks.WATER)) continue;
                    serverLevel.destroyBlock(p, false);
                }
            }
        }

        serverLevel.sendParticles(ParticleTypes.SPLASH, center.x, center.y, center.z, 48,
            3.0D, 2.5D, 3.0D, 0.25D);
        serverLevel.sendParticles(TOXIC_WATER, center.x, center.y, center.z, 32,
            3.5D, 2.0D, 3.5D, 0.12D);
        this.discard();
    }
}
