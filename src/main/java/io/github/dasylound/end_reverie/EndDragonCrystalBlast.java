package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 终焉龙晶引爆：原版爆炸引擎炸出不规整弹坑 + 五倍末影水晶伤害 +
 * 坑底黑曜石/哭泣的黑曜石/末地石结晶层 + 播下八方向根须生长器。
 */
public final class EndDragonCrystalBlast {
    private EndDragonCrystalBlast() {}

    public static void detonate(ServerLevel level, Vec3 center, Entity source, Entity owner) {
        int half = EndDragonCrystalSpec.DAMAGE_HALF_EXTENT;
        BlockPos origin = BlockPos.containing(center);
        AABB box = new AABB(
            origin.getX() - half, origin.getY() - half, origin.getZ() - half,
            origin.getX() + half + 1, origin.getY() + half + 1, origin.getZ() + half + 1);

        // 1. 对 30×30×30 内所有生物造成五倍末影水晶爆炸伤害（投掷者自身免伤）
        DamageSource damageSource = level.damageSources().explosion(source, owner);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (owner != null && living == owner) continue;
            if (!living.isAlive()) continue;
            living.hurtServer(level, damageSource, EndDragonCrystalSpec.BLAST_DAMAGE);
        }

        // 2. 调用原版爆炸引擎：射线破坏天然生成锯齿状、不规整的真实弹坑，并带原版爆炸音效/震屏/方块飞溅
        level.explode(source, center.x, center.y, center.z,
            EndDragonCrystalSpec.BLAST_POWER, false, Level.ExplosionInteraction.BLOCK);

        // 3. 龙息紫光粒子补强
        level.playSound(null, center.x, center.y, center.z,
            SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 3.0F, 0.7F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z,
            3, 0.5D, 0.5D, 0.5D, 0.0D);
        level.sendParticles(ParticleTypes.PORTAL, center.x, center.y, center.z,
            220, 14.0D, 10.0D, 14.0D, 0.8D);
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
            100, 10.0D, 8.0D, 10.0D, 0.5D);

        // 4. 坑底结晶铺层：立刻在弹坑底部不规则长出黑曜石/哭泣的黑曜石/末地石与尖刺
        int floorBlocks = coatCraterFloor(level, origin);

        // 5. 从中心播下八方向根须生长器，继续贴地蔓延 5 秒
        level.addFreshEntity(new EndDragonCrystalRootsEntity(level, origin));
        EndReverie.logInfo("[EndDragonCrystal] detonated at " + origin
            + ", damage=" + EndDragonCrystalSpec.BLAST_DAMAGE
            + ", blastPower=" + EndDragonCrystalSpec.BLAST_POWER
            + ", floorCrystals=" + floorBlocks);
    }

    /** 挑选根须结晶方块（黑曜石 / 哭泣的黑曜石 / 末地石）。 */
    public static Block randomRootBlock(ServerLevel level) {
        return EndDragonCrystalSpec.ROOT_BLOCKS.get(
            level.getRandom().nextInt(EndDragonCrystalSpec.ROOT_BLOCKS.size()));
    }

    /** 找到 (x,z) 列自 fromY 向下的第一个实心方块顶面；找不到返回 minY+1。 */
    public static int surfaceBelow(ServerLevel level, int x, int z, int fromY) {
        int minY = level.getMinY() + 1;
        int maxY = level.getMaxY() - 1;
        int start = Math.min(fromY, maxY - 1);
        for (int y = start; y >= minY; y--) {
            if (!level.getBlockState(new BlockPos(x, y, z)).isAir()) {
                return y + 1;
            }
        }
        return minY + 1;
    }

    /** 只在可替换的空气/浅水等位置放置结晶块，避免破坏不可破坏方块。 */
    public static boolean placeRoot(ServerLevel level, BlockPos pos) {
        if (pos.getY() < level.getMinY() + 1 || pos.getY() > level.getMaxY() - 1) return false;
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && !state.canBeReplaced()) return false;
        level.setBlock(pos, randomRootBlock(level).defaultBlockState(), 3);
        return true;
    }

    private static int coatCraterFloor(ServerLevel level, BlockPos origin) {
        int r = EndDragonCrystalSpec.FLOOR_RADIUS;
        int maxY = level.getMaxY() - 1;
        int placed = 0;
        for (int x = origin.getX() - r; x <= origin.getX() + r; x++) {
            for (int z = origin.getZ() - r; z <= origin.getZ() + r; z++) {
                int dx = x - origin.getX();
                int dz = z - origin.getZ();
                // 圆形 + 随机起伏的边缘，杜绝方方正正的铺装
                double radius = r - 2.0D + level.getRandom().nextDouble() * 3.0D;
                if (dx * dx + dz * dz > radius * radius) continue;

                int floor = surfaceBelow(level, x, z, origin.getY());
                if (floor < origin.getY() - (r + 4)) continue;
                if (level.getRandom().nextFloat() > EndDragonCrystalSpec.FLOOR_COVER_CHANCE) continue;

                BlockPos base = new BlockPos(x, floor, z);
                if (!placeRoot(level, base)) continue;
                placed++;
                if (level.getRandom().nextFloat() < EndDragonCrystalSpec.FLOOR_SPIKE_CHANCE) {
                    int h = 1 + level.getRandom().nextInt(EndDragonCrystalSpec.FLOOR_SPIKE_HEIGHT);
                    for (int i = 1; i <= h; i++) {
                        BlockPos up = base.above(i);
                        if (up.getY() > maxY) break;
                        if (!placeRoot(level, up)) break;
                        placed++;
                    }
                }
                if (placed % 8 == 0) {
                    level.sendParticles(ParticleTypes.PORTAL,
                        base.getX() + 0.5D, base.getY() + 0.5D, base.getZ() + 0.5D,
                        2, 0.25D, 0.25D, 0.25D, 0.02D);
                }
            }
        }
        return placed;
    }
}
