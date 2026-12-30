package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 海龙欧格娜自然生成管控：
 * 1. 自然刷新时二次把关 2000 格间隔并登记坐标；
 * 2. 存档兜底：若存档中尚无任何海龙，在玩家附近远海主动生成一只并登记，
 *    确保「一定能在存档里生成」，也方便测试与遭遇。
 */
public final class OgnaPopulation {

    private static final Logger LOGGER = LogManager.getLogger(OgnaPopulation.class);
    private static int tickCounter = 0;

    private OgnaPopulation() {}

    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        var mob = event.getEntity();
        if (!(mob instanceof OgnaEntity ogna)) return;
        if (event.getSpawnReason() != EntitySpawnReason.NATURAL) return;
        if (!(mob.level() instanceof ServerLevel level)) return;

        BlockPos pos = mob.blockPosition();
        if (!OgnaRegistry.hasSpacing(level, pos.getX(), pos.getZ())) {
            event.setSpawnCancelled(true);
            return;
        }
        OgnaRegistry.get(level).register(pos);
        ogna.setPersistenceRequired();
        LOGGER.info("[End-Reverie] 海龙欧格娜·古希法路莎自然生成于 {}（间隔 ≥ {} 格）",
            pos, OgnaRegistry.MIN_SPACING);
    }

    /** 存档兜底：每 100 tick 检查一次，若存档里还没有海龙则在玩家附近远海生成一只 */
    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        if (++tickCounter % 100 != 0) return;
        ServerLevel level = event.server().overworld();
        if (level == null || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        if (!OgnaRegistry.get(level).getPositions().isEmpty()) return;
        if (!level.getEntitiesOfClass(OgnaEntity.class,
                new net.minecraft.world.phys.AABB(level.getWorldBorder().getMinX(), level.getMinY(),
                        level.getWorldBorder().getMinZ(), level.getWorldBorder().getMaxX(),
                        level.getMaxY(), level.getWorldBorder().getMaxZ()))
                .isEmpty()) return;

        Player player = level.players().isEmpty() ? null : level.players().get(0);
        if (player == null) return;

        BlockPos spot = findNearbyOpenSea(level, player.blockPosition());
        if (spot == null) return;

        OgnaEntity ogna = new OgnaEntity(EndReverie.OGNA.get(), level);
        ogna.setPos(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D);
        ogna.setPersistenceRequired();
        level.addFreshEntity(ogna);
        OgnaRegistry.get(level).register(spot);
        LOGGER.info("[End-Reverie] 存档首次海龙欧格娜生成于 {}（远海、间隔 ≥ {} 格）",
            spot, OgnaRegistry.MIN_SPACING);
    }

    /** 在玩家周围由近及远寻找水深 ≥16 格、远离陆地的远海位置 */
    private static BlockPos findNearbyOpenSea(ServerLevel level, BlockPos origin) {
        int sea = level.getSeaLevel();
        int[] radii = {80, 128, 192, 288, 448, 640, 896};
        for (int radius : radii) {
            for (int attempt = 0; attempt < 24; attempt++) {
                double angle = (attempt / 24.0D) * Math.PI * 2.0D + level.random.nextDouble() * 0.2D;
                int x = origin.getX() + (int) Math.round(Math.cos(angle) * radius);
                int z = origin.getZ() + (int) Math.round(Math.sin(angle) * radius);
                // 只探测已经加载的区块：读取未加载区块的方块会触发服务端同步生成区块，
                // 新图刚进服时会在玩家周围几百格外强制生成大量区块，把主线程卡住几十秒
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                // 生成点放海面下 12 格；isOpenDeepSea 自起点向上检查水柱，
                // 故从海面下 28 格起查 16 格，确认其下方确有 ≥16 格深水
                BlockPos pos = new BlockPos(x, sea - 12, z);
                if (OgnaEntity.isOpenDeepSea(level, new BlockPos(x, sea - 28, z), 16)
                    && OgnaRegistry.hasSpacing(level, x, z)) {
                    return pos;
                }
            }
        }
        return null;
    }
}
