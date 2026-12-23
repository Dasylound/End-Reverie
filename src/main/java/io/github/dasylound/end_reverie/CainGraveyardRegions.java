package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 把「该隐墓地」群系按确定性网格划分为连通片，保证每一片都恰好对应
 * 一座该隐族城堡与至少一个狼人巢穴，且完全不依赖区块生成顺序或 SavedData。
 *
 * <p>做法：
 * <ol>
 *   <li>世界按 64 格 cell 采样地表群系，4 邻域连通的墓地 cell 组成一片（Component）。</li>
 *   <li>为避免大陆级连片墓地只生成一座城堡，再按 1024 格 shard（= 16 cell，
 *       与两个结构集的 512 格 region 对齐）分片；每个 shard 内的连通片独立计算。</li>
 *   <li>每片以「片内字典序最小的 cell」为规范 ID，映射到它所属 512 格 region 的
 *       random_spread 候选 chunk；只有该候选 chunk 负责生成本片的城堡与巢穴。
 *       由于 random_spread 每个 region 恰有一个候选，每片被且仅被处理一次。</li>
 * </ol>
 * 两处结构集 cain_castle / werewolf_den 必须使用相同的 placement。
 */
public final class CainGraveyardRegions {

    /** 群系采样网格边长（格） */
    public static final int CELL = 64;
    /** 单个分片包含的 cell 数；1024 = 2 × 512，保证负责候选落在本分片内 */
    public static final int SHARD_CELLS = 16;
    public static final int SHARD_BLOCKS = CELL * SHARD_CELLS;

    private record CellKey(long seed, int cx, int cz) {}

    /** 群系采样缓存，避免同一 cell 在 /locate 与结构生成间被重复采样 */
    private static final Map<CellKey, Boolean> CELL_CACHE = new ConcurrentHashMap<>();

    private CainGraveyardRegions() {}

    /** 一个连通的该隐墓地片（限于单个 shard 内） */
    public static final class Component {
        private final int shardBaseCellX;
        private final int shardBaseCellZ;
        private final boolean[][] mask;
        public final int minCellX;
        public final int minCellZ;
        public final int cellCount;

        Component(int shardBaseCellX, int shardBaseCellZ, boolean[][] mask,
                  int minCellX, int minCellZ, int cellCount) {
            this.shardBaseCellX = shardBaseCellX;
            this.shardBaseCellZ = shardBaseCellZ;
            this.mask = mask;
            this.minCellX = minCellX;
            this.minCellZ = minCellZ;
            this.cellCount = cellCount;
        }

        public boolean containsCell(int gcx, int gcz) {
            int i = gcx - shardBaseCellX;
            int j = gcz - shardBaseCellZ;
            return i >= 0 && i < SHARD_CELLS && j >= 0 && j < SHARD_CELLS && mask[i][j];
        }

        /** 遍历片内所有 cell 中心 */
        public void forEachCell(java.util.function.IntConsumer consumer) {
            for (int i = 0; i < SHARD_CELLS; i++) {
                for (int j = 0; j < SHARD_CELLS; j++) {
                    if (mask[i][j]) {
                        consumer.accept(pack(shardBaseCellX + i, shardBaseCellZ + j));
                    }
                }
            }
        }

        public static int unpackX(int packed) { return packed >> 16; }
        public static int unpackZ(int packed) { return packed & 0xFFFF; }
    }

    private static int pack(int cx, int cz) {
        return (cx << 16) | (cz & 0xFFFF);
    }

    /** 判断某个 64 格 cell 的中心地表是否属于该隐墓地群系 */
    public static boolean isGraveyardCell(Structure.GenerationContext context, int gcx, int gcz) {
        if (CELL_CACHE.size() > 300_000) {
            CELL_CACHE.clear();
        }
        return CELL_CACHE.computeIfAbsent(new CellKey(context.seed(), gcx, gcz), key -> {
            int x = gcx * CELL + CELL / 2;
            int z = gcz * CELL + CELL / 2;
            int y = context.chunkGenerator().getBaseHeight(
                x, z, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState());
            Holder<Biome> biome = context.biomeSource().getNoiseBiome(
                QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
                context.randomState().sampler());
            return context.validBiome().test(biome);
        });
    }

    /** 计算本 cell 所属墓地片，经规范 ID 映射到对应候选 chunk */
    public static Optional<Component> componentForCell(Structure.GenerationContext context, int gcx, int gcz) {
        if (!isGraveyardCell(context, gcx, gcz)) return Optional.empty();
        int shardX = Math.floorDiv(gcx, SHARD_CELLS);
        int shardZ = Math.floorDiv(gcz, SHARD_CELLS);
        return allComponentsInShard(context, shardX, shardZ).stream()
            .filter(comp -> comp.containsCell(gcx, gcz))
            .findFirst();
    }

    /** 返回由指定候选 chunk 负责的全部墓地片（该候选必须来自 cain_castle / werewolf_den 结构集） */
    public static List<Component> componentsForCandidate(Structure.GenerationContext context, ChunkPos candidate) {
        int shardX = Math.floorDiv(candidate.getMiddleBlockX(), SHARD_BLOCKS);
        int shardZ = Math.floorDiv(candidate.getMiddleBlockZ(), SHARD_BLOCKS);
        List<Component> result = new ArrayList<>();
        for (Component comp : allComponentsInShard(context, shardX, shardZ)) {
            if (responsibleCandidate(context, comp.minCellX, comp.minCellZ).equals(candidate)) {
                result.add(comp);
            }
        }
        return result;
    }

    /** 规范最小 cell 所属 512 格 region 的 random_spread 候选 chunk */
    public static ChunkPos responsibleCandidate(Structure.GenerationContext context, int minCellX, int minCellZ) {
        RandomSpreadStructurePlacement placement = placement(context.registryAccess());
        int spacing = placement.spacing();
        int regionChunkX = Math.floorDiv(minCellX * CELL >> 4, spacing) * spacing;
        int regionChunkZ = Math.floorDiv(minCellZ * CELL >> 4, spacing) * spacing;
        return placement.getPotentialStructureChunk(context.seed(), regionChunkX, regionChunkZ);
    }

    /** 两个结构集共用的 placement */
    public static RandomSpreadStructurePlacement placement(RegistryAccess access) {
        var set = access.lookupOrThrow(Registries.STRUCTURE_SET).getOptional(EndReverie.id("cain_castle"));
        if (set.isPresent() && set.get().placement() instanceof RandomSpreadStructurePlacement p) {
            return p;
        }
        return new RandomSpreadStructurePlacement(32, 24, RandomSpreadType.LINEAR, 20261223);
    }

    /** 取 cell 中心的地表高度 */
    public static int cellSurfaceY(Structure.GenerationContext context, int gcx, int gcz) {
        int x = gcx * CELL + CELL / 2;
        int z = gcz * CELL + CELL / 2;
        return context.chunkGenerator().getBaseHeight(
            x, z, Heightmap.Types.WORLD_SURFACE_WG,
            context.heightAccessor(), context.randomState());
    }

    /** 取任意世界坐标的地表高度 */
    public static int surfaceY(Structure.GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(
            x, z, Heightmap.Types.WORLD_SURFACE_WG,
            context.heightAccessor(), context.randomState());
    }

    /** 取 cell 中心坐标 */
    public static BlockPos cellCenter(int gcx, int gcz) {
        return new BlockPos(gcx * CELL + CELL / 2, 0, gcz * CELL + CELL / 2);
    }

    /** 供外部判断某个世界坐标是否在某个墓地片的范围内 */
    public static Optional<Component> componentAt(Structure.GenerationContext context, int x, int z) {
        return componentForCell(context, Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
    }

    /** 诊断用：列出某分片内所有连通片（按最小 cell 排序） */
    public static List<Component> allComponentsInShard(Structure.GenerationContext context, int shardX, int shardZ) {
        int baseX = shardX * SHARD_CELLS;
        int baseZ = shardZ * SHARD_CELLS;
        List<Component> result = new ArrayList<>();
        boolean[][] visited = new boolean[SHARD_CELLS][SHARD_CELLS];
        int[] queueI = new int[SHARD_CELLS * SHARD_CELLS];
        int[] queueJ = new int[SHARD_CELLS * SHARD_CELLS];
        for (int i = 0; i < SHARD_CELLS; i++) {
            for (int j = 0; j < SHARD_CELLS; j++) {
                if (!isGraveyardCell(context, baseX + i, baseZ + j) || visited[i][j]) continue;
                int head = 0, tail = 0;
                queueI[tail] = i; queueJ[tail] = j; tail++;
                visited[i][j] = true;
                boolean[][] mask = new boolean[SHARD_CELLS][SHARD_CELLS];
                int minI = i, minJ = j, count = 0;
                while (head < tail) {
                    int ci = queueI[head], cj = queueJ[head]; head++;
                    mask[ci][cj] = true;
                    count++;
                    if (ci < minI || (ci == minI && cj < minJ)) { minI = ci; minJ = cj; }
                    if (ci > 0 && isGraveyardCell(context, baseX + ci - 1, baseZ + cj) && !visited[ci - 1][cj]) {
                        visited[ci - 1][cj] = true; queueI[tail] = ci - 1; queueJ[tail] = cj; tail++;
                    }
                    if (ci + 1 < SHARD_CELLS && isGraveyardCell(context, baseX + ci + 1, baseZ + cj) && !visited[ci + 1][cj]) {
                        visited[ci + 1][cj] = true; queueI[tail] = ci + 1; queueJ[tail] = cj; tail++;
                    }
                    if (cj > 0 && isGraveyardCell(context, baseX + ci, baseZ + cj - 1) && !visited[ci][cj - 1]) {
                        visited[ci][cj - 1] = true; queueI[tail] = ci; queueJ[tail] = cj - 1; tail++;
                    }
                    if (cj + 1 < SHARD_CELLS && isGraveyardCell(context, baseX + ci, baseZ + cj + 1) && !visited[ci][cj + 1]) {
                        visited[ci][cj + 1] = true; queueI[tail] = ci; queueJ[tail] = cj + 1; tail++;
                    }
                }
                result.add(new Component(baseX, baseZ, mask, baseX + minI, baseZ + minJ, count));
            }
        }
        result.sort((a, b) -> {
            int c = Integer.compare(a.minCellX, b.minCellX);
            return c != 0 ? c : Integer.compare(a.minCellZ, b.minCellZ);
        });
        return result;
    }
}
