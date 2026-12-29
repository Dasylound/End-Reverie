package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 格式化终焉龙晶引爆：第一版原样复刻——五倍水晶伤害 + 30³ 规整清场 + 八方向根须。 */
public final class FormattedDragonCrystalBlast {
    private FormattedDragonCrystalBlast() {}

    public static void detonate(ServerLevel level, Vec3 center, Entity source, Entity owner) {
        int half = FormattedDragonCrystalSpec.CLEAR_HALF_EXTENT;
        BlockPos origin = BlockPos.containing(center);
        AABB box = new AABB(
            origin.getX() - half, origin.getY() - half, origin.getZ() - half,
            origin.getX() + half, origin.getY() + half, origin.getZ() + half);

        // 1. 对立方体内所有生物造成五倍末影水晶爆炸伤害（投掷者自身免伤）
        DamageSource damageSource = level.damageSources().explosion(source, owner);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (owner != null && living == owner) continue;
            if (!living.isAlive()) continue;
            living.hurtServer(level, damageSource, FormattedDragonCrystalSpec.BLAST_DAMAGE);
        }

        // 2. 清空 30×30×30 内全部可破坏方块（保留基岩与屏障，避免炸穿世界底）
        int minY = Math.max(level.getMinY() + 1, origin.getY() - half);
        int maxY = Math.min(level.getMaxY() - 1, origin.getY() + half - 1);
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = origin.getX() - half; x < origin.getX() + half; x++) {
            for (int z = origin.getZ() - half; z < origin.getZ() + half; z++) {
                for (int y = minY; y <= maxY; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(p);
                    if (state.isAir() || state.getBlock() == Blocks.BEDROCK
                        || state.getBlock() == Blocks.BARRIER
                        || state.getBlock() == Blocks.END_PORTAL_FRAME
                        || state.getBlock() == Blocks.STRUCTURE_BLOCK) continue;
                    level.setBlock(p, air, 3);
                }
            }
        }

        // 3. 终焉爆发的音效与紫黑龙息粒子
        level.playSound(null, center.x, center.y, center.z,
            SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 4.0F, 0.6F);
        level.playSound(null, center.x, center.y, center.z,
            SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 3.0F, 0.7F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z,
            3, 0.5D, 0.5D, 0.5D, 0.0D);
        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z,
            60, 6.0D, 6.0D, 6.0D, 0.4D);
        level.sendParticles(ParticleTypes.PORTAL, center.x, center.y, center.z,
            220, 14.0D, 10.0D, 14.0D, 0.8D);
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
            100, 10.0D, 8.0D, 10.0D, 0.5D);

        // 4. 从中心播下八方向根须生长器
        level.addFreshEntity(new FormattedDragonCrystalRootsEntity(level, origin));
        EndReverie.logInfo("[FormattedDragonCrystal] detonated at " + origin
            + ", damage=" + FormattedDragonCrystalSpec.BLAST_DAMAGE
            + ", cleared=" + (half * 2) + "x" + (half * 2) + "x" + (half * 2));
    }
}
