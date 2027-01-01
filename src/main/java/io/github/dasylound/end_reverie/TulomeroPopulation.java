package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 图洛美罗自然生成管控：
 * 1. 自然刷新时把关：只在远离陆地的海洋（深水 ≥12 格、离岸 ≥24 格）生成，
 *    700 格内已有同类则取消并登记新坐标；
 * 2. 主动生成兜底：每 60 tick 在在线玩家周围 72~560 格的多个半径、多个方向寻找远海深水候选点，
 *    把原本只靠原版刷怪池（候选范围仅玩家周围 128 格）几乎刷不出的图洛美罗补出来，
 *    受同样的远海与 700 格间距约束，不会超密度。
 * 主动生成只检查已加载区块，绝不在主线程触发同步区块加载。
 */
public final class TulomeroPopulation {

    private static final Logger LOGGER = LogManager.getLogger(TulomeroPopulation.class);

    /** 主动生成检查间隔（tick） */
    private static final int CHECK_INTERVAL = 60;
    /** 候选搜索半径（格），全部小于 700 格间距 */
    private static final int[] SEARCH_RADII = {72, 112, 160, 224, 304, 416, 560};
    /** 每个半径上均匀尝试的方向数 */
    private static final int ANGLES = 16;
    /** 候选点周边需要已加载的区块半径（远海判定采样 ±24 格 → 覆盖 5×5 区块） */
    private static final int LOADED_CHUNK_RADIUS = 2;

    private static int tickCounter = 0;

    private TulomeroPopulation() {}

    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        var mob = event.getEntity();
        if (!(mob instanceof TulomeroEntity tulomero)) return;
        if (event.getSpawnReason() != EntitySpawnReason.NATURAL) return;
        if (!(mob.level() instanceof ServerLevel level)) return;

        BlockPos pos = mob.blockPosition();
        if (!TulomeroRegistry.hasSpacing(level, pos.getX(), pos.getZ())) {
            event.setSpawnCancelled(true);
            return;
        }
        TulomeroRegistry.get(level).register(pos);
        tulomero.setPersistenceRequired();
        LOGGER.info("[End-Reverie] 海怪图洛美罗自然生成于 {}（间距 ≥ {} 格）", pos, TulomeroRegistry.MIN_SPACING);
    }

    /** 周期性在玩家周围远海寻找候选点并自然生成；每个周期最多生成一只 */
    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        if (++tickCounter % CHECK_INTERVAL != 0) return;
        ServerLevel level = event.server().overworld();
        if (level == null || level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (level.players().isEmpty()) return;

        for (Player player : level.players()) {
            if (player.isSpectator()) continue;
            BlockPos spot = findNearbyOpenSea(level, player.blockPosition());
            if (spot == null) continue;

            TulomeroEntity tulomero = new TulomeroEntity(EndReverie.TULOMERO.get(), level);
            tulomero.snapTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D,
                level.random.nextFloat() * 360.0F, 0.0F);
            tulomero.setPersistenceRequired();
            if (level.addFreshEntity(tulomero)) {
                TulomeroRegistry.get(level).register(spot);
                LOGGER.info("[End-Reverie] 海怪图洛美罗自然生成于 {}（远海，间距 ≥ {} 格）",
                    spot, TulomeroRegistry.MIN_SPACING);
            }
            return; // 每个周期最多生成一只，避免瞬间扎堆
        }
    }

    /**
     * 在玩家周围由近及远寻找满足生成条件的远海海床位置：
     * 已加载区块 + 海洋群系 + 水深 ≥12 格贴海床 + 离岸 ≥24 格 + 700 格内无同类。
     */
    private static BlockPos findNearbyOpenSea(ServerLevel level, BlockPos origin) {
        for (int radius : SEARCH_RADII) {
            double baseAngle = level.random.nextDouble() * Math.PI * 2.0D;
            for (int attempt = 0; attempt < ANGLES; attempt++) {
                double angle = baseAngle + (Math.PI * 2.0D) * attempt / ANGLES;
                int x = origin.getX() + (int) Math.round(Math.cos(angle) * radius);
                int z = origin.getZ() + (int) Math.round(Math.sin(angle) * radius);
                // 仅内存查询：候选点 ±24 格采样涉及的 5×5 区块必须全部已加载，不触发加载/生成
                if (!isNeighborhoodLoaded(level, x, z, LOADED_CHUNK_RADIUS)) continue;
                // 海床上方第一格（与原版 OCEAN_FLOOR 生成高度一致）
                int floorY = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                BlockPos candidate = new BlockPos(x, floorY, z);
                // 复用自然生成判定：群系、水深、贴海床、离岸、700 格间距一次把关
                if (TulomeroEntity.checkTulomeroSpawnRules(EndReverie.TULOMERO.get(), level,
                        EntitySpawnReason.NATURAL, candidate, level.random)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    /** 仅做内存查询（hasChunk 不触发加载/生成） */
    private static boolean isNeighborhoodLoaded(ServerLevel level, int x, int z, int chunkRadius) {
        int cx = x >> 4;
        int cz = z >> 4;
        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                if (!level.hasChunk(cx + dx, cz + dz)) return false;
            }
        }
        return true;
    }
}
