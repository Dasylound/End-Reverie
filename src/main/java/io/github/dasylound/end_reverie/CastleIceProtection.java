package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 旧存档冰雪城堡的永冻改造：把城堡包围盒内已加载区块中残留的原版冰（minecraft:ice）
 * 就地换成永冻冰 {@link EndReverie#CASTLE_ICE}，避免宫殿补灯后被灯光融化。
 *
 * <p>只扫描 {@code level.hasChunk} 为真的区块（纯内存检查，不触发主线程同步加载），
 * 未加载区块先跳过，等玩家靠近加载后再补；每次调用最多处理 {@value #MAX_CHUNKS_PER_CALL} 个区块列，
 * 整座城堡（约 6×8 个区块列）在一两秒内分批完成。
 */
public final class CastleIceProtection {

    private static final int MAX_CHUNKS_PER_CALL = 2;

    /**
     * 主宫殿照明覆盖范围（模板坐标，略放宽到墙面/天花外侧）：补灯前先确保这一区域已加载的冰全部转换，
     * 避免新放的发光冰砖先把附近残存的原版冰融掉。
     */
    private static final int PALACE_MIN_X = 24;
    private static final int PALACE_MAX_X = 64;
    private static final int PALACE_MIN_Y = 6;
    private static final int PALACE_MAX_Y = 42;
    private static final int PALACE_MIN_Z = 62;
    private static final int PALACE_MAX_Z = 109;

    /** 每座旧城堡的扫描进度：区块列清单、已完成标记与游标 */
    private static final class Progress {
        final List<ChunkPos> columns;
        final boolean[] done;
        final List<ChunkPos> palaceColumns;
        int cursor;
        int remaining;
        boolean palaceDone;

        Progress(List<ChunkPos> columns, List<ChunkPos> palaceColumns) {
            this.columns = columns;
            this.done = new boolean[columns.size()];
            this.remaining = columns.size();
            this.palaceColumns = palaceColumns;
        }
    }

    private static final Map<String, Progress> PROGRESS = new HashMap<>();

    private CastleIceProtection() {}

    /** 把给定城堡原点覆盖范围内、已加载区块中的原版冰转为永冻冰（增量执行，可反复调用） */
    public static void retrofitLoaded(ServerLevel level, BlockPos origin) {
        String key = level.dimension().identifier() + "@" + origin.asLong();
        Progress progress = PROGRESS.get(key);
        if (progress == null) {
            progress = new Progress(buildColumns(origin),
                buildColumns(origin.getX() + PALACE_MIN_X, origin.getZ() + PALACE_MIN_Z,
                    origin.getX() + PALACE_MAX_X, origin.getZ() + PALACE_MAX_Z));
            PROGRESS.put(key, progress);
        }
        int minX = origin.getX();
        int maxX = origin.getX() + IceCastleStructure.SIZE_X - 1;
        int minY = origin.getY();
        int maxY = origin.getY() + IceCastleStructure.SIZE_Y - 1;
        int minZ = origin.getZ();
        int maxZ = origin.getZ() + IceCastleStructure.SIZE_Z - 1;

        int processed = 0;
        int scanned = 0;
        int converted = 0;
        BlockState frozen = EndReverie.CASTLE_ICE.get().defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        // 第一步：主宫殿区域（灯光覆盖范围）的区块全部加载后，一次性转换整片区域；
        // 放在补灯之前完成，避免新灯先融化附近残存的原版冰。
        if (!progress.palaceDone) {
            boolean allLoaded = true;
            for (ChunkPos cp : progress.palaceColumns) {
                if (!level.hasChunk(cp.x, cp.z)) {
                    allLoaded = false;
                    break;
                }
            }
            if (allLoaded) {
                converted += convertBox(level, cursor, frozen,
                    origin.getX() + PALACE_MIN_X, origin.getX() + PALACE_MAX_X,
                    origin.getY() + PALACE_MIN_Y, origin.getY() + PALACE_MAX_Y,
                    origin.getZ() + PALACE_MIN_Z, origin.getZ() + PALACE_MAX_Z);
                progress.palaceDone = true;
            }
        }

        // 第二步：城堡其余区域按区块列分批增量转换（仅已加载区块，未加载的等玩家靠近再补）
        while (progress.remaining > 0 && processed < MAX_CHUNKS_PER_CALL && scanned < progress.columns.size()) {
            int idx = progress.cursor;
            progress.cursor = (progress.cursor + 1) % progress.columns.size();
            scanned++;
            if (progress.done[idx]) {
                continue;
            }
            ChunkPos cp = progress.columns.get(idx);
            if (!level.hasChunk(cp.x, cp.z)) {
                // 未加载区块留待玩家靠近后再处理，这里绝不触发同步加载
                continue;
            }
            progress.done[idx] = true;
            progress.remaining--;
            processed++;
            int x0 = Math.max(minX, cp.getMinBlockX());
            int x1 = Math.min(maxX, cp.getMaxBlockX());
            int z0 = Math.max(minZ, cp.getMinBlockZ());
            int z1 = Math.min(maxZ, cp.getMaxBlockZ());
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = minY; y <= maxY; y++) {
                        cursor.set(x, y, z);
                        if (level.getBlockState(cursor).is(Blocks.ICE)) {
                            level.setBlock(cursor, frozen, 2);
                            converted++;
                        }
                    }
                }
            }
        }
        if (progress.remaining == 0) {
            PROGRESS.remove(key);
        }
        if (converted > 0) {
            EndReverie.logInfo("[End-Reverie] 旧冰雪城堡的冰已转为永冻冰：" + converted + " 格（" + origin + "）");
        }
    }

    /** 把给定坐标盒内所有原版冰换成永冻冰；调用方保证涉及区块均已加载 */
    private static int convertBox(ServerLevel level, BlockPos.MutableBlockPos cursor, BlockState frozen,
                                  int x0, int x1, int y0, int y1, int z0, int z1) {
        int converted = 0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    cursor.set(x, y, z);
                    if (level.getBlockState(cursor).is(Blocks.ICE)) {
                        level.setBlock(cursor, frozen, 2);
                        converted++;
                    }
                }
            }
        }
        return converted;
    }

    private static List<ChunkPos> buildColumns(BlockPos origin) {
        return buildColumns(origin.getX(), origin.getZ(),
            origin.getX() + IceCastleStructure.SIZE_X - 1, origin.getZ() + IceCastleStructure.SIZE_Z - 1);
    }

    private static List<ChunkPos> buildColumns(int minBlockX, int minBlockZ, int maxBlockX, int maxBlockZ) {
        int minCx = minBlockX >> 4;
        int maxCx = maxBlockX >> 4;
        int minCz = minBlockZ >> 4;
        int maxCz = maxBlockZ >> 4;
        List<ChunkPos> columns = new ArrayList<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                columns.add(new ChunkPos(cx, cz));
            }
        }
        return columns;
    }
}
