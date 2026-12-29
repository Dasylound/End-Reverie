package io.github.dasylound.end_reverie;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「原始绯菌群系」的岛级划分：
 * - 末地外岛按 4 格网格、用原版末地 erosion（end_islands）噪声判定陆地，连通陆地组成一座岛；
 * - 每座岛按 (世界种子, 岛范围) 确定性抽签，1/3 概率整岛变为原始绯菌群系；
 * - 群系源（TheEndBiomeSource）与地表特性（EndFungusFeature）共用同一份划分，避免群系与地表错位。
 */
public final class PrimordialFungusBiome {
    public static final ResourceKey<Biome> BIOME_KEY = ResourceKey.create(
        Registries.BIOME,
        Identifier.fromNamespaceAndPath("end_reverie", "primordial_fungus")
    );

    /** 地形岛判定网格（格）；同时对应群系的 quart 网格。 */
    public static final int GRID = 4;
    /** 原版末地大岛（highlands + midlands）的 erosion 下界。 */
    public static final double LAND_MIN_EROSION = -0.0625D;
    public static final long NO_SEED = Long.MIN_VALUE;

    private static final int MAX_CELLS = 100_000;
    private static final int MAX_CACHE = 400_000;

    private static final Object LOCK = new Object();
    private static final ConcurrentHashMap<Long, Island> CELL_INDEX = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Boolean> LAND_CACHE = new ConcurrentHashMap<>();
    private static volatile long cacheSeed = NO_SEED;
    private static volatile Holder<Biome> cachedHolder;

    /** 一座连通的外岛（按 erosion 陆地网格）。 */
    public static final class Island {
        public final int minGx, minGz, maxGx, maxGz;
        public final int width, depth;
        public final long[] mask;
        public final long[] cells;
        public final boolean selected;

        Island(int minGx, int minGz, int maxGx, int maxGz, long[] mask, long[] cells, boolean selected) {
            this.minGx = minGx;
            this.minGz = minGz;
            this.maxGx = maxGx;
            this.maxGz = maxGz;
            this.width = maxGx - minGx + 1;
            this.depth = maxGz - minGz + 1;
            this.mask = mask;
            this.cells = cells;
            this.selected = selected;
        }

        public boolean maskAt(int gx, int gz) {
            int ix = gx - minGx;
            int iz = gz - minGz;
            if (ix < 0 || iz < 0 || ix >= width || iz >= depth) return false;
            int idx = ix + iz * width;
            return (mask[idx >>> 6] & (1L << (idx & 63))) != 0L;
        }
    }

    private PrimordialFungusBiome() {}

    private static long pack(int gx, int gz) {
        return ((long) gx << 32) ^ (gz & 0xffffffffL);
    }

    private static double erosionAt(DensityFunction erosion, int gx, int gz) {
        return erosion.compute(new DensityFunction.SinglePointContext(
            gx * GRID + GRID / 2, 0, gz * GRID + GRID / 2));
    }

    private static boolean isLand(DensityFunction erosion, int gx, int gz) {
        return erosionAt(erosion, gx, gz) >= LAND_MIN_EROSION;
    }

    // ==================== 当前服务器（种子 / 群系 Holder） ====================

    public static long currentSeed() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return NO_SEED;
        try {
            return server.getWorldData().worldGenOptions().seed();
        } catch (Throwable t) {
            return NO_SEED;
        }
    }

    public static void capture(net.minecraft.core.HolderGetter<Biome> getter) {
        if (getter == null) return;
        try {
            Holder.Reference<Biome> h = getter.get(BIOME_KEY).orElse(null);
            if (h != null) cachedHolder = h;
        } catch (Throwable ignored) {
        }
    }

    public static Holder<Biome> biomeHolder() {
        Holder<Biome> captured = cachedHolder;
        if (captured != null) return captured;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        Holder<Biome> h;
        try {
            h = server.registryAccess().lookupOrThrow(Registries.BIOME).get(BIOME_KEY).orElse(null);
        } catch (Throwable t) {
            return null;
        }
        if (h != null) cachedHolder = h;
        return h;
    }

    // ==================== 岛划分查询 ====================

    /** 查 (gx, gz) 所在岛；非陆地返回 null。 */
    public static Island getIsland(long seed, DensityFunction erosion, int gx, int gz) {
        if (seed == NO_SEED || erosion == null) return null;
        if (cacheSeed != seed) ensureSeed(seed);
        long key = pack(gx, gz);
        Island known = CELL_INDEX.get(key);
        if (known != null) return known;
        Boolean land = LAND_CACHE.get(key);
        if (Boolean.FALSE.equals(land)) return null;

        synchronized (LOCK) {
            if (cacheSeed != seed) ensureSeed(seed);
            if (LAND_CACHE.size() > MAX_CACHE || CELL_INDEX.size() > MAX_CACHE) {
                LAND_CACHE.clear();
                CELL_INDEX.clear();
            }
            known = CELL_INDEX.get(key);
            if (known != null) return known;
            land = LAND_CACHE.get(key);
            if (Boolean.FALSE.equals(land)) return null;
            if (!isLand(erosion, gx, gz)) {
                LAND_CACHE.put(key, Boolean.FALSE);
                return null;
            }
            Island isl = buildIsland(seed, erosion, gx, gz);
            if (isl == null) {
                LAND_CACHE.put(key, Boolean.FALSE);
                return null;
            }
            for (long c : isl.cells) {
                CELL_INDEX.put(c, isl);
                LAND_CACHE.put(c, Boolean.TRUE);
            }
            return isl;
        }
    }

    public static boolean isSelected(long seed, DensityFunction erosion, int gx, int gz) {
        Island isl = getIsland(seed, erosion, gx, gz);
        return isl != null && isl.selected;
    }

    private static void ensureSeed(long seed) {
        synchronized (LOCK) {
            if (cacheSeed == seed) return;
            LAND_CACHE.clear();
            CELL_INDEX.clear();
            cacheSeed = seed;
        }
    }

    private static Island buildIsland(long seed, DensityFunction erosion, int sgx, int sgz) {
        HashSet<Long> seen = new HashSet<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        ArrayList<Long> cells = new ArrayList<>();
        long start = pack(sgx, sgz);
        seen.add(start);
        queue.add(start);
        int minGx = sgx, maxGx = sgx, minGz = sgz, maxGz = sgz;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

        while (!queue.isEmpty() && cells.size() < MAX_CELLS) {
            long cur = queue.poll();
            cells.add(cur);
            int gx = (int) (cur >> 32);
            int gz = (int) cur;
            if (gx < minGx) minGx = gx;
            if (gx > maxGx) maxGx = gx;
            if (gz < minGz) minGz = gz;
            if (gz > maxGz) maxGz = gz;
            for (int[] d : dirs) {
                int nx = gx + d[0];
                int nz = gz + d[1];
                long nk = pack(nx, nz);
                if (!seen.add(nk)) continue;
                if (isLand(erosion, nx, nz)) {
                    queue.add(nk);
                } else {
                    LAND_CACHE.putIfAbsent(nk, Boolean.FALSE);
                }
            }
        }
        if (cells.isEmpty()) return null;

        int width = maxGx - minGx + 1;
        int depth = maxGz - minGz + 1;
        long[] mask = new long[Math.max(1, (width * depth + 63) / 64)];
        long[] cellArr = new long[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            long c = cells.get(i);
            cellArr[i] = c;
            int gx = (int) (c >> 32);
            int gz = (int) c;
            int idx = (gx - minGx) + (gz - minGz) * width;
            mask[idx >>> 6] |= 1L << (idx & 63);
        }

        RandomSource rng = RandomSource.create(seed
            ^ ((long) minGx * 341873128712L)
            ^ ((long) minGz * 132897987541L)
            ^ 0x5DEECE66DL);
        boolean selected = rng.nextFloat() < (1.0F / 3.0F);
        return new Island(minGx, minGz, maxGx, maxGz, mask, cellArr, selected);
    }
}
