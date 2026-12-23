package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;

/**
 * 下级吸血鬼种群控制：
 * - 仅自然生成于该隐墓地群系（由 biome_modifier 限制），全群系地表均可生成；
 * - 距任意已生成狼人巢穴中心 110 格内不自然生成（刷怪蛋/指令/召唤不受影响）；
 * - 已加载守备范围内维持 20~70 只：低于 20 时在玩家附近的墓地区域补刷，
 *   达到 70 时取消新的自然生成；召唤物不计入自然种群。
 */
public final class LowerVampirePopulation {

    public static final int MIN_COUNT = 20;
    public static final int MAX_COUNT = 70;
    /** 距任意狼人巢穴中心的最小水平距离（格） */
    public static final int DEN_MIN_DISTANCE = 110;
    public static final String SUMMONED_TAG = "end_reverie_summoned";

    private static final long CHECK_INTERVAL = 80L;
    private static final int MAX_REPLENISH_PER_CHECK = 4;
    private static int cachedNaturalCount = 0;

    private LowerVampirePopulation() {}

    /** 自然刷怪到达上限或落入狼人巢穴 110 格内时取消生成 */
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        if (event.getEntity().getType() != EndReverie.LOWER_VAMPIRE.get()) return;
        if (event.getSpawnReason() != EntitySpawnReason.NATURAL) return;
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;

        BlockPos pos = event.getEntity().blockPosition();
        if (WerewolfDenRegistry.distanceToNearestDen(level, pos.getX(), pos.getZ()) < DEN_MIN_DISTANCE) {
            event.setSpawnCancelled(true);
            return;
        }
        if (cachedNaturalCount >= MAX_COUNT) {
            event.setSpawnCancelled(true);
        } else {
            cachedNaturalCount++;
        }
    }

    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        ServerLevel level = event.server().overworld();
        if (level.getGameTime() % CHECK_INTERVAL != 0L) return;

        int count = 0;
        for (LowerVampireEntity mob : level.getEntities(EndReverie.LOWER_VAMPIRE.get(), e -> true)) {
            if (!mob.isAlive() || mob.getPersistentData().getBoolean(SUMMONED_TAG).orElse(false)) continue;
            count++;
        }
        cachedNaturalCount = count;
        if (count >= MIN_COUNT) return;

        int target = Math.min(MAX_REPLENISH_PER_CHECK, MIN_COUNT - count);
        int spawned = 0;
        for (Player player : level.players()) {
            if (spawned >= target) break;
            BlockPos playerPos = player.blockPosition();
            if (!level.getBiome(playerPos).is(CainGraveyard.BIOME_KEY)) continue;

            for (int tries = 0; tries < 48 && spawned < target; tries++) {
                int x = playerPos.getX() + level.random.nextInt(49) - 24;
                int z = playerPos.getZ() + level.random.nextInt(49) - 24;
                if (!level.hasChunk(x >> 4, z >> 4)) continue;

                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (y <= level.getMinY() + 1 || y >= level.getMaxY() - 4) continue;
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.getBiome(pos).is(CainGraveyard.BIOME_KEY)) continue;
                if (WerewolfDenRegistry.distanceToNearestDen(level, x, z) < DEN_MIN_DISTANCE) continue;
                if (!level.getBlockState(pos.below()).isSolid()) continue;
                if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;

                LowerVampireEntity mob = new LowerVampireEntity(EndReverie.LOWER_VAMPIRE.get(), level);
                mob.setPos(x + 0.5D, y, z + 0.5D);
                mob.setYRot(level.random.nextFloat() * 360.0F);
                mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
                level.addFreshEntity(mob);
                spawned++;
            }
        }
    }
}
