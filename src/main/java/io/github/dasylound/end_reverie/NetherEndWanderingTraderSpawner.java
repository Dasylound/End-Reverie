package io.github.dasylound.end_reverie;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;

/**
 * 让流浪商人在下界和末地也按原版主世界的规则生成：
 * 初始延迟 24000 tick，每 1200 tick 结算一次，每 24000 tick 以递增概率（25% 起，每次失败 +25%，上限 75%）尝试生成，
 * 尝试时 1/10 概率实际生成；生成 2 只行商羊驼并设置 48000 tick 消失延迟。
 * 下界不按 WORLD_SURFACE 取高度（会落在基岩顶），改为在玩家附近上下搜索可站立位置。
 */
public final class NetherEndWanderingTraderSpawner {
    private static final int TICK_DELAY = 1200;
    private static final int SPAWN_DELAY = 24000;
    private static final int MIN_SPAWN_CHANCE = 25;
    private static final int MAX_SPAWN_CHANCE = 75;
    private static final int SPAWN_CHANCE_INCREASE = 25;

    private static final Map<ServerLevel, Tracker> TRACKERS = new IdentityHashMap<>();

    private NetherEndWanderingTraderSpawner() {}

    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (!(event.level() instanceof ServerLevel level)) return;
        if (!level.dimension().equals(Level.NETHER) && !level.dimension().equals(Level.END)) return;
        Tracker tracker = TRACKERS.get(level);
        if (tracker == null) {
            tracker = new Tracker();
            TRACKERS.put(level, tracker);
        }
        tracker.tick(level);
    }

    private static final class Tracker {
        private final RandomSource random = RandomSource.create();
        private int tickDelay = TICK_DELAY;
        private int spawnDelay = SPAWN_DELAY;
        private int spawnChance = MIN_SPAWN_CHANCE;

        void tick(ServerLevel level) {
            if (!level.getGameRules().get(GameRules.SPAWN_WANDERING_TRADERS)) return;
            if (--tickDelay > 0) return;
            tickDelay = TICK_DELAY;
            spawnDelay -= TICK_DELAY;
            if (spawnDelay > 0) return;
            spawnDelay = SPAWN_DELAY;
            int chance = spawnChance;
            spawnChance = Mth.clamp(spawnChance + SPAWN_CHANCE_INCREASE, MIN_SPAWN_CHANCE, MAX_SPAWN_CHANCE);
            if (random.nextInt(100) > chance) return;
            if (spawn(level)) {
                spawnChance = MIN_SPAWN_CHANCE;
            }
        }

        private boolean spawn(ServerLevel level) {
            ServerPlayer player = level.getRandomPlayer();
            if (player == null) return true;
            if (random.nextInt(10) != 0) return false;

            BlockPos playerPos = player.blockPosition();
            Optional<BlockPos> meeting = level.getPoiManager().find(
                holder -> holder.is(PoiTypes.MEETING),
                pos -> true,
                playerPos,
                48,
                PoiManager.Occupancy.ANY);
            BlockPos home = meeting.orElse(playerPos);

            BlockPos spawnPos = findSpawnPositionNear(level, home, 48, player.getBlockY());
            if (spawnPos == null || !hasEnoughSpace(level, spawnPos)) return false;
            if (level.getBiome(spawnPos).is(BiomeTags.WITHOUT_WANDERING_TRADER_SPAWNS)) return false;

            WanderingTrader trader = EntityType.WANDERING_TRADER.spawn(level, spawnPos, EntitySpawnReason.EVENT);
            if (trader == null) return false;
            for (int i = 0; i < 2; i++) {
                tryToSpawnLlamaFor(level, trader, 4);
            }
            trader.setDespawnDelay(48000);
            trader.setWanderTarget(home);
            trader.setHomeTo(home, 16);
            return true;
        }

        private BlockPos findSpawnPositionNear(ServerLevel level, BlockPos center, int range, int refY) {
            SpawnPlacementType placement = SpawnPlacements.getPlacementType(EntityType.WANDERING_TRADER);
            for (int attempt = 0; attempt < 10; attempt++) {
                int x = center.getX() + random.nextInt(range * 2) - range;
                int z = center.getZ() + random.nextInt(range * 2) - range;
                int y;
                if (level.dimension().equals(Level.NETHER)) {
                    y = findNetherY(level, x, z, refY, placement);
                    if (y == Integer.MIN_VALUE) continue;
                } else {
                    y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                }
                BlockPos pos = new BlockPos(x, y, z);
                if (placement.isSpawnPositionOk(level, pos, EntityType.WANDERING_TRADER)) {
                    return pos;
                }
            }
            return null;
        }

        /** 下界不能直接用 WORLD_SURFACE（会取到基岩顶），改为在参考高度上下寻找可站立位置。 */
        private int findNetherY(ServerLevel level, int x, int z, int refY, SpawnPlacementType placement) {
            int top = Math.min(level.getMaxY() - 1, refY + 24);
            int bottom = Math.max(level.getMinY(), refY - 48);
            for (int y = top; y >= bottom; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (placement.isSpawnPositionOk(level, pos, EntityType.WANDERING_TRADER)) {
                    return y;
                }
            }
            return Integer.MIN_VALUE;
        }

        private boolean hasEnoughSpace(ServerLevel level, BlockPos pos) {
            for (BlockPos p : BlockPos.betweenClosed(pos, pos.offset(1, 2, 1))) {
                if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return false;
            }
            return true;
        }

        private void tryToSpawnLlamaFor(ServerLevel level, WanderingTrader trader, int range) {
            BlockPos pos = findSpawnPositionNear(level, trader.blockPosition(), range, trader.getBlockY());
            if (pos == null) return;
            TraderLlama llama = EntityType.TRADER_LLAMA.spawn(level, pos, EntitySpawnReason.EVENT);
            if (llama != null) {
                llama.setLeashedTo(trader, true);
            }
        }
    }
}
