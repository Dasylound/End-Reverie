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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;

/**
 * 把「该隐墓地」群系按确定性网格划分为连通片，保证每一连通片恰好对应
 * 一座该隐族城堡与至少一个狼人巢穴，且完全不依赖区块生成顺序或 SavedData。
 *
 * <p>做法：
 * <ol>
 *   <li>世界按 64 格 cell 采样地表群系，4 邻域连通的墓地 cell 组成一片；
 *       连通搜索窗口为 ±2048 格（总宽 4160 格），覆盖存档中常见的整片墓地。</li>
 *   <li>每片以「片内字典序最小的 cell（锚点）」为规范 ID，映射到它所属
 *       512 格 region 的 random_spread 候选 chunk；只有该候选 chunk 负责生成本片，
 *       因此同一连通片无论从哪个候选出发，都会算出同一锚点、只放一座城堡。</li>
 * </ol>
 * 两处结构集 cain_castle / werewolf_den 必须使用相同的 placement。
 */
public final class CainGraveyardRegions {

    /** 群系采样网格边长（格） */
    public static final int CELL = 64;
    /** 连通搜索半径（cell）；±32 cell = ±2048 格，总宽 4160 格 */
    public static final int WINDOW_RADIUS = 32;
    /** 候选 chunk 周围扫描其负责锚点的半径（cell）；候选间距 128 格 = 2 cell，取 ±4 cell 覆盖全部可能锚点 */
    private static final int CANDIDATE_SCAN_RADIUS = 4;
    /** 巢穴候选反查锚点的半径（cell）；候选须贴近所属端点（≤192 格），±4 cell 足以覆盖 */
    private static final int DEN_CANDIDATE_SCAN_RADIUS = 4;
    /** 巢穴候选与城堡候选之间的最小距离（格）：城堡 100 格内绝不生成巢穴 */
    private static final int DEN_MIN_CASTLE_GAP = 100;
    /** 巢穴候选距所属端点的最大偏移（格），保证巢穴紧贴墓地边缘 */
    private static final int DEN_MAX_CORNER_OFFSET = 192;
    private static final int WINDOW_DIAMETER = WINDOW_RADIUS * 2 + 1;
    /** 候选周边群系/归属采样偏移（格） */
    private static final int[] CANDIDATE_SAMPLE = {-128, -64, 0, 64, 128};

    private record CellKey(long seed, int cx, int cz) {}
    private record SurfaceKey(long seed, int x, int z) {}
    private record DenCandidateKey(long seed, int ax, int az, int cx, int cz, int sx, int sz) {}

    /** 高度图缓存：/locate 与结构生成反复查询同一批坐标，避免重复跑噪声 */
    private static final Map<SurfaceKey, Integer> SURFACE_Y_CACHE = new ConcurrentHashMap<>();
    /** 群系采样缓存，避免同一 cell 在 /locate 与结构生成间被重复采样 */
    private static final Map<CellKey, Boolean> CELL_CACHE = new ConcurrentHashMap<>();
    /** 候选 -> 城堡片结果缓存 */
    private static final Map<CellKey, List<Component>> CANDIDATE_COMPONENTS_CACHE = new ConcurrentHashMap<>();
    /** 候选 -> 巢穴目标结果缓存（/locate 的主要热点） */
    private static final Map<CellKey, List<DenTarget>> DEN_TARGETS_CACHE = new ConcurrentHashMap<>();
    /** 端点 -> 巢穴候选结果缓存 */
    private static final Map<DenCandidateKey, ChunkPos> DEN_CANDIDATE_CACHE = new ConcurrentHashMap<>();
    /** cell -> 所属连通片锚点（打包 int），仅缓存未触及窗口边界的完整结果 */
    private static final Map<CellKey, Integer> ANCHOR_CACHE = new ConcurrentHashMap<>();
    /** 锚点 -> 连通片组件缓存，避免巢穴反查时重复 BFS */
    private static final Map<CellKey, Component> ANCHOR_COMPONENT_CACHE = new ConcurrentHashMap<>();
    /** 锚点 -> 该片四端坐标缓存 */
    private static final Map<CellKey, List<BlockPos>> ANCHOR_CORNERS_CACHE = new ConcurrentHashMap<>();
    /** 候选 chunk -> 是否已被任意墓地片用作城堡 start */
    private static final Map<CellKey, Boolean> CASTLE_CANDIDATE_CACHE = new ConcurrentHashMap<>();

    /** 一片墓地某一端的巢穴生成目标 */
    public record DenTarget(Component comp, BlockPos corner, ChunkPos castleStart) {}

    private CainGraveyardRegions() {}

    /** 一个连通的该隐墓地片 */
    public static final class Component {
        public final int minCellX;
        public final int minCellZ;
        public final int cellCount;
        private final Set<Integer> cells;

        Component(Set<Integer> cells, int minCellX, int minCellZ) {
            this.cells = cells;
            this.minCellX = minCellX;
            this.minCellZ = minCellZ;
            this.cellCount = cells.size();
        }

        public boolean containsCell(int gcx, int gcz) {
            return cells.contains(pack(gcx, gcz));
        }

        public void forEachCell(IntConsumer consumer) {
            for (int p : cells) {
                consumer.accept(p);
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
        if (CELL_CACHE.size() > 400_000) {
            CELL_CACHE.clear();
            SURFACE_Y_CACHE.clear();
            ANCHOR_CACHE.clear();
            ANCHOR_COMPONENT_CACHE.clear();
            ANCHOR_CORNERS_CACHE.clear();
            CASTLE_CANDIDATE_CACHE.clear();
            CANDIDATE_COMPONENTS_CACHE.clear();
            DEN_TARGETS_CACHE.clear();
            DEN_CANDIDATE_CACHE.clear();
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

    /** 返回由指定候选 chunk 负责的全部连通墓地片 */
    public static List<Component> componentsForCandidate(Structure.GenerationContext context, ChunkPos candidate) {
        if (CANDIDATE_COMPONENTS_CACHE.size() > 20_000) CANDIDATE_COMPONENTS_CACHE.clear();
        return CANDIDATE_COMPONENTS_CACHE.computeIfAbsent(
            new CellKey(context.seed(), candidate.x, candidate.z),
            k -> computeComponentsForCandidate(context, candidate));
    }

    private static List<Component> computeComponentsForCandidate(Structure.GenerationContext context, ChunkPos candidate) {
        int ccx = Math.floorDiv(candidate.getMiddleBlockX(), CELL);
        int ccz = Math.floorDiv(candidate.getMiddleBlockZ(), CELL);
        Set<Integer> anchors = new HashSet<>();
        for (int dx = -CANDIDATE_SCAN_RADIUS; dx <= CANDIDATE_SCAN_RADIUS; dx++) {
            for (int dz = -CANDIDATE_SCAN_RADIUS; dz <= CANDIDATE_SCAN_RADIUS; dz++) {
                int gcx = ccx + dx;
                int gcz = ccz + dz;
                if (!isGraveyardCell(context, gcx, gcz)) continue;
                int anchor = anchorForCell(context, gcx, gcz);
                if (responsibleCandidate(context, Component.unpackX(anchor), Component.unpackZ(anchor))
                    .equals(candidate)) {
                    anchors.add(anchor);
                }
            }
        }
        List<Component> result = new ArrayList<>();
        for (int anchor : anchors) {
            result.add(componentForAnchor(context, Component.unpackX(anchor), Component.unpackZ(anchor)));
        }
        return result;
    }

    /**
     * 返回由指定候选 chunk 负责的狼人巢穴生成目标（每片该隐墓地最边缘的四端各一个）。
     * 巢穴使用与城堡不同的候选 start，强制距城堡 ≥100 格，
     * 且该候选不能被任何墓地片用作城堡 start。
     */
    public static List<DenTarget> denTargetsForCandidate(Structure.GenerationContext context, ChunkPos candidate) {
        if (DEN_TARGETS_CACHE.size() > 20_000) DEN_TARGETS_CACHE.clear();
        return DEN_TARGETS_CACHE.computeIfAbsent(
            new CellKey(context.seed(), candidate.x, candidate.z),
            k -> computeDenTargets(context, candidate));
    }

    private static List<DenTarget> computeDenTargets(Structure.GenerationContext context, ChunkPos candidate) {
        int ccx = Math.floorDiv(candidate.getMiddleBlockX(), CELL);
        int ccz = Math.floorDiv(candidate.getMiddleBlockZ(), CELL);
        Set<Integer> anchors = new HashSet<>();
        for (int dx = -DEN_CANDIDATE_SCAN_RADIUS; dx <= DEN_CANDIDATE_SCAN_RADIUS; dx++) {
            for (int dz = -DEN_CANDIDATE_SCAN_RADIUS; dz <= DEN_CANDIDATE_SCAN_RADIUS; dz++) {
                int gcx = ccx + dx;
                int gcz = ccz + dz;
                if (!isGraveyardCell(context, gcx, gcz)) continue;
                anchors.add(anchorForCell(context, gcx, gcz));
            }
        }
        List<DenTarget> result = new ArrayList<>();
        for (int anchor : anchors) {
            Component comp = cachedComponentForAnchor(context,
                Component.unpackX(anchor), Component.unpackZ(anchor));
            ChunkPos castle = responsibleCandidate(context, comp.minCellX, comp.minCellZ);
            if (castle.equals(candidate)) continue;
            for (BlockPos corner : cachedCorners(context, comp)) {
                ChunkPos den = denCandidateForCorner(context, comp, corner, castle);
                if (den != null && den.equals(candidate)) {
                    result.add(new DenTarget(comp, corner, castle));
                }
            }
        }
        return result;
    }

    /** 一片连通墓地最边缘的四端：四象限中距片中心最远的真实墓地 cell 中心 */
    public static List<BlockPos> cachedCorners(Structure.GenerationContext context, Component comp) {
        if (ANCHOR_CORNERS_CACHE.size() > 20_000) ANCHOR_CORNERS_CACHE.clear();
        return ANCHOR_CORNERS_CACHE.computeIfAbsent(
            new CellKey(context.seed(), comp.minCellX, comp.minCellZ),
            k -> computeCorners(comp));
    }

    private static List<BlockPos> computeCorners(Component comp) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (int p : comp.cells) {
            int x = Component.unpackX(p), z = Component.unpackZ(p);
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }
        double cx = (minX + maxX) / 2.0, cz = (minZ + maxZ) / 2.0;
        BlockPos[] best = new BlockPos[4];
        double[] bestD = {-1, -1, -1, -1};
        for (int p : comp.cells) {
            int x = Component.unpackX(p), z = Component.unpackZ(p);
            int q = (x >= cx ? 1 : 0) + (z >= cz ? 2 : 0);
            double d = Math.hypot(x - cx, z - cz);
            if (d > bestD[q]) {
                bestD[q] = d;
                best[q] = new BlockPos(x * CELL + CELL / 2, 0, z * CELL + CELL / 2);
            }
        }
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : best) if (p != null) out.add(p);
        return out;
    }

    /** 为某个端点挑选最贴近它的合法巢穴候选；距城堡 <100 格或已作城堡 start 的候选一律排除 */
    public static ChunkPos denCandidateForCorner(
        Structure.GenerationContext context, Component comp, BlockPos corner, ChunkPos castle
    ) {
        if (DEN_CANDIDATE_CACHE.size() > 50_000) DEN_CANDIDATE_CACHE.clear();
        return DEN_CANDIDATE_CACHE.computeIfAbsent(
            new DenCandidateKey(context.seed(), comp.minCellX, comp.minCellZ,
                corner.getX(), corner.getZ(), castle.x, castle.z),
            k -> computeDenCandidateForCorner(context, comp, corner, castle));
    }

    private static ChunkPos computeDenCandidateForCorner(
        Structure.GenerationContext context, Component comp, BlockPos corner, ChunkPos castle
    ) {
        RandomSpreadStructurePlacement placement = placement(context.registryAccess());
        int spacing = placement.spacing();
        int baseCX = Math.floorDiv(corner.getX() >> 4, spacing) * spacing;
        int baseCZ = Math.floorDiv(corner.getZ() >> 4, spacing) * spacing;
        List<ChunkPos> candidates = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                ChunkPos c = placement.getPotentialStructureChunk(
                    context.seed(), baseCX + dx * spacing, baseCZ + dz * spacing);
                double fromCastle = Math.hypot(
                    c.getMiddleBlockX() - castle.getMiddleBlockX(),
                    c.getMiddleBlockZ() - castle.getMiddleBlockZ());
                if (fromCastle < DEN_MIN_CASTLE_GAP) continue;
                double fromCorner = Math.hypot(
                    c.getMiddleBlockX() - corner.getX(), c.getMiddleBlockZ() - corner.getZ());
                if (fromCorner > DEN_MAX_CORNER_OFFSET) continue;
                if (isCastleCandidate(context, c)) continue;
                boolean inComp = false;
                for (int sx : CANDIDATE_SAMPLE) {
                    for (int sz : CANDIDATE_SAMPLE) {
                        if (comp.containsCell(
                            Math.floorDiv(c.getMiddleBlockX() + sx, CELL),
                            Math.floorDiv(c.getMiddleBlockZ() + sz, CELL))) {
                            inComp = true;
                        }
                    }
                }
                if (!inComp) continue;
                candidates.add(c);
            }
        }
        if (candidates.isEmpty()) return null;
        candidates.sort((a, b) -> Double.compare(
            Math.hypot(a.getMiddleBlockX() - corner.getX(), a.getMiddleBlockZ() - corner.getZ()),
            Math.hypot(b.getMiddleBlockX() - corner.getX(), b.getMiddleBlockZ() - corner.getZ())));
        // 优先挑真正能放下半坡洞口的候选，避免选中合法但找不到落点的 start 导致整片无巢穴
        BlockPos summit = CainCastleStructure.findSummit(context, comp, castle).orElse(null);
        if (summit != null) {
            for (int i = 0; i < Math.min(3, candidates.size()); i++) {
                ChunkPos c = candidates.get(i);
                if (WerewolfDenStructure.hasValidDenSite(context, comp, summit, c)) return c;
            }
        }
        return candidates.get(0);
    }

    /** 候选是否已被任意墓地片用作城堡 start（缓存，保证巢穴绝不与城堡共用 start） */
    public static boolean isCastleCandidate(Structure.GenerationContext context, ChunkPos candidate) {
        if (CASTLE_CANDIDATE_CACHE.size() > 100_000) CASTLE_CANDIDATE_CACHE.clear();
        return CASTLE_CANDIDATE_CACHE.computeIfAbsent(
            new CellKey(context.seed(), candidate.x, candidate.z), k -> {
                for (int sx : CANDIDATE_SAMPLE) {
                    for (int sz : CANDIDATE_SAMPLE) {
                        int gcx = Math.floorDiv(candidate.getMiddleBlockX() + sx, CELL);
                        int gcz = Math.floorDiv(candidate.getMiddleBlockZ() + sz, CELL);
                        if (!isGraveyardCell(context, gcx, gcz)) continue;
                        int anchor = anchorForCell(context, gcx, gcz);
                        if (responsibleCandidate(context,
                            Component.unpackX(anchor), Component.unpackZ(anchor)).equals(candidate)) {
                            return true;
                        }
                    }
                }
                return false;
            });
    }

    private static Component cachedComponentForAnchor(Structure.GenerationContext context, int ax, int az) {
        if (ANCHOR_COMPONENT_CACHE.size() > 20_000) ANCHOR_COMPONENT_CACHE.clear();
        return ANCHOR_COMPONENT_CACHE.computeIfAbsent(
            new CellKey(context.seed(), ax, az), k -> componentForAnchor(context, ax, az));
    }

    /** 计算任意墓地 cell 所属连通片的规范锚点（最小 cell） */
    public static int anchorForCell(Structure.GenerationContext context, int gcx, int gcz) {
        CellKey key = new CellKey(context.seed(), gcx, gcz);
        Integer cached = ANCHOR_CACHE.get(key);
        if (cached != null) return cached;

        boolean[][] window = new boolean[WINDOW_DIAMETER][WINDOW_DIAMETER];
        boolean[][] visited = new boolean[WINDOW_DIAMETER][WINDOW_DIAMETER];
        int[] cells = new int[WINDOW_DIAMETER * WINDOW_DIAMETER];
        int count = 0;
        for (int i = 0; i < WINDOW_DIAMETER; i++) {
            for (int j = 0; j < WINDOW_DIAMETER; j++) {
                window[i][j] = isGraveyardCell(context, gcx - WINDOW_RADIUS + i, gcz - WINDOW_RADIUS + j);
            }
        }
        int startI = WINDOW_RADIUS, startJ = WINDOW_RADIUS;
        if (!window[startI][startJ]) return pack(gcx, gcz);

        int[] queueI = new int[cells.length];
        int[] queueJ = new int[cells.length];
        int head = 0, tail = 0;
        queueI[tail] = startI; queueJ[tail] = startJ; tail++;
        visited[startI][startJ] = true;
        int minI = startI, minJ = startJ;
        boolean touchedEdge = false;

        while (head < tail) {
            int ci = queueI[head], cj = queueJ[head]; head++;
            cells[count++] = pack(gcx - WINDOW_RADIUS + ci, gcz - WINDOW_RADIUS + cj);
            if (ci < minI || (ci == minI && cj < minJ)) { minI = ci; minJ = cj; }
            if (ci == 0 || ci == WINDOW_DIAMETER - 1 || cj == 0 || cj == WINDOW_DIAMETER - 1) {
                touchedEdge = true;
            }
            if (ci > 0 && window[ci - 1][cj] && !visited[ci - 1][cj]) {
                visited[ci - 1][cj] = true; queueI[tail] = ci - 1; queueJ[tail] = cj; tail++;
            }
            if (ci + 1 < WINDOW_DIAMETER && window[ci + 1][cj] && !visited[ci + 1][cj]) {
                visited[ci + 1][cj] = true; queueI[tail] = ci + 1; queueJ[tail] = cj; tail++;
            }
            if (cj > 0 && window[ci][cj - 1] && !visited[ci][cj - 1]) {
                visited[ci][cj - 1] = true; queueI[tail] = ci; queueJ[tail] = cj - 1; tail++;
            }
            if (cj + 1 < WINDOW_DIAMETER && window[ci][cj + 1] && !visited[ci][cj + 1]) {
                visited[ci][cj + 1] = true; queueI[tail] = ci; queueJ[tail] = cj + 1; tail++;
            }
        }

        int anchor = pack(gcx - WINDOW_RADIUS + minI, gcz - WINDOW_RADIUS + minJ);
        // 同一 (gcx,gcz) 的结果必然相同，可直接缓存；
        // 只有连通片完全落在窗口内时，才把结果扩散缓存给片内其他 cell，避免截断污染
        ANCHOR_CACHE.put(key, anchor);
        if (!touchedEdge) {
            for (int k = 0; k < count; k++) {
                ANCHOR_CACHE.put(new CellKey(context.seed(),
                    Component.unpackX(cells[k]), Component.unpackZ(cells[k])), anchor);
            }
        }
        return anchor;
    }

    /** 从规范锚点重建完整连通片 */
    public static Component componentForAnchor(Structure.GenerationContext context, int anchorX, int anchorZ) {
        boolean[][] window = new boolean[WINDOW_DIAMETER][WINDOW_DIAMETER];
        boolean[][] visited = new boolean[WINDOW_DIAMETER][WINDOW_DIAMETER];
        for (int i = 0; i < WINDOW_DIAMETER; i++) {
            for (int j = 0; j < WINDOW_DIAMETER; j++) {
                window[i][j] = isGraveyardCell(context, anchorX - WINDOW_RADIUS + i, anchorZ - WINDOW_RADIUS + j);
            }
        }
        int startI = WINDOW_RADIUS, startJ = WINDOW_RADIUS;
        Set<Integer> cells = new HashSet<>();
        if (!window[startI][startJ]) {
            cells.add(pack(anchorX, anchorZ));
            return new Component(cells, anchorX, anchorZ);
        }
        int[] queueI = new int[WINDOW_DIAMETER * WINDOW_DIAMETER];
        int[] queueJ = new int[WINDOW_DIAMETER * WINDOW_DIAMETER];
        int head = 0, tail = 0;
        queueI[tail] = startI; queueJ[tail] = startJ; tail++;
        visited[startI][startJ] = true;
        int minI = WINDOW_RADIUS, minJ = WINDOW_RADIUS;
        while (head < tail) {
            int ci = queueI[head], cj = queueJ[head]; head++;
            cells.add(pack(anchorX - WINDOW_RADIUS + ci, anchorZ - WINDOW_RADIUS + cj));
            if (ci < minI || (ci == minI && cj < minJ)) { minI = ci; minJ = cj; }
            if (ci > 0 && window[ci - 1][cj] && !visited[ci - 1][cj]) {
                visited[ci - 1][cj] = true; queueI[tail] = ci - 1; queueJ[tail] = cj; tail++;
            }
            if (ci + 1 < WINDOW_DIAMETER && window[ci + 1][cj] && !visited[ci + 1][cj]) {
                visited[ci + 1][cj] = true; queueI[tail] = ci + 1; queueJ[tail] = cj; tail++;
            }
            if (cj > 0 && window[ci][cj - 1] && !visited[ci][cj - 1]) {
                visited[ci][cj - 1] = true; queueI[tail] = ci; queueJ[tail] = cj - 1; tail++;
            }
            if (cj + 1 < WINDOW_DIAMETER && window[ci][cj + 1] && !visited[ci][cj + 1]) {
                visited[ci][cj + 1] = true; queueI[tail] = ci; queueJ[tail] = cj + 1; tail++;
            }
        }
        return new Component(cells, anchorX - WINDOW_RADIUS + minI, anchorZ - WINDOW_RADIUS + minJ);
    }

    /** 取离规范锚点最近的 random_spread 候选 chunk；
     *  候选每 128 格一个，这样每片墓地都能绑定到紧邻自身的 start，
     *  保证城堡/巢穴落在 start ±8 区块内（MC 的结构传播半径限制） */
    public static ChunkPos responsibleCandidate(Structure.GenerationContext context, int minCellX, int minCellZ) {
        RandomSpreadStructurePlacement placement = placement(context.registryAccess());
        int spacing = placement.spacing();
        int anchorX = minCellX * CELL + CELL / 2;
        int anchorZ = minCellZ * CELL + CELL / 2;
        int baseCX = Math.floorDiv(anchorX >> 4, spacing) * spacing;
        int baseCZ = Math.floorDiv(anchorZ >> 4, spacing) * spacing;
        ChunkPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkPos c = placement.getPotentialStructureChunk(
                    context.seed(), baseCX + dx * spacing, baseCZ + dz * spacing);
                double d = Math.hypot(c.getMiddleBlockX() - anchorX, c.getMiddleBlockZ() - anchorZ);
                if (d < bestDist) {
                    bestDist = d;
                    best = c;
                }
            }
        }
        return best;
    }

    /** 两个结构集共用的 placement */
    public static RandomSpreadStructurePlacement placement(RegistryAccess access) {
        var set = access.lookupOrThrow(Registries.STRUCTURE_SET).getOptional(EndReverie.id("cain_castle"));
        if (set.isPresent() && set.get().placement() instanceof RandomSpreadStructurePlacement p) {
            return p;
        }
        return new RandomSpreadStructurePlacement(8, 4, RandomSpreadType.LINEAR, 20261223);
    }

    /** 取任意世界坐标的地表高度（带缓存，避免 /locate 反复跑噪声） */
    public static int surfaceY(Structure.GenerationContext context, int x, int z) {
        if (SURFACE_Y_CACHE.size() > 400_000) SURFACE_Y_CACHE.clear();
        return SURFACE_Y_CACHE.computeIfAbsent(
            new SurfaceKey(context.seed(), x, z),
            k -> context.chunkGenerator().getBaseHeight(
                x, z, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState()));
    }

    /** 取某个世界坐标所属的连通墓地片 */
    public static Optional<Component> componentAt(Structure.GenerationContext context, int x, int z) {
        int gcx = Math.floorDiv(x, CELL);
        int gcz = Math.floorDiv(z, CELL);
        if (!isGraveyardCell(context, gcx, gcz)) return Optional.empty();
        int anchor = anchorForCell(context, gcx, gcz);
        return Optional.of(componentForAnchor(context,
            Component.unpackX(anchor), Component.unpackZ(anchor)));
    }
}
