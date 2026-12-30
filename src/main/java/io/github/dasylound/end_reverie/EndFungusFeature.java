package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 末地绯菌岩与幕湖生成：
 * - 主岛保持原有分散小片；
 * - 每个外岛独立判定 1/3 概率拥有绯菌地块：有则是一整块贴合岛形、占全岛面积 1/2~2/3 的连续区域；
 * - 地块内围为厚绯菌岩、外圈为普通绯菌岩；地块有概率隆起成小山丘（加高末地石），山丘内可能有带洞口的山洞；
 * - 外岛绯菌地块边缘较高概率刷幕湖：湖是固定水位、偏河的椭圆（岸线略不规则）、盆底混入逐列随机起伏；河顺着地表、中心深两岸浅；
 * - 每个区块只修改自己范围内的列，避免特性写入半径把大块裁成方形小片。
 */
public class EndFungusFeature extends Feature<NoneFeatureConfiguration> {
    private static final double MAIN_ISLAND_RADIUS = 1024.0D;
    private static final int SCAN_TOP = 128;
    private static final int MERGE_SEARCH = 14;
    private static final int GRID = 4;
    private static final int LAND_MIN_Y = 25;
    private static final int MAX_ISLAND_CELLS = 6000;
    private static final int SECTORS = 32;
    private static final double TAU = Math.PI * 2.0D;

    /** 跨区块共享的外岛计划缓存（同种子同岛返回同一份计划）。 */
    private static final ConcurrentHashMap<PlanKey, IslandPlan> PLANS = new ConcurrentHashMap<>();

    private record PlanKey(long seed, int minGx, int minGz) {}

    private static final class CaveSpec {
        final double x, y, z, rx, ry, rz;
        final double outerX, outerY, outerZ, tunnelR;

        CaveSpec(double x, double y, double z, double rx, double ry, double rz,
                 double outerX, double outerY, double outerZ, double tunnelR) {
            this.x = x; this.y = y; this.z = z;
            this.rx = rx; this.ry = ry; this.rz = rz;
            this.outerX = outerX; this.outerY = outerY; this.outerZ = outerZ;
            this.tunnelR = tunnelR;
        }

        boolean carves(double px, double py, double pz) {
            double dx = (px - x) / rx;
            double dy = (py - y) / ry;
            double dz = (pz - z) / rz;
            if (dx * dx + dy * dy + dz * dz <= 1.0D) return true;
            // 洞口隧道：从山丘外侧斜向连通到洞室
            double ax = outerX, ay = outerY, az = outerZ;
            double bx = x - ax, by = y - ay, bz = z - az;
            double len2 = bx * bx + by * by + bz * bz;
            if (len2 <= 1.0E-6D) return false;
            double t = ((px - ax) * bx + (py - ay) * by + (pz - az) * bz) / len2;
            if (t < 0.0D || t > 1.0D) return false;
            double cx = ax + bx * t, cy = ay + by * t, cz = az + bz * t;
            double ddx = px - cx, ddy = py - cy, ddz = pz - cz;
            return ddx * ddx + ddy * ddy + ddz * ddz <= tunnelR * tunnelR;
        }
    }

    private static final class LakeSpec {
        final long salt;
        final boolean river;
        final double cx, cz;
        final int rx, rz;
        final double angle;
        final int length;
        /** 湖面固定水位（仅湖使用，取湖岸圈内最低地表再低 2 格，避免溢流）；河跟随当地地表。 */
        final int waterY;
        /** 最深处格数（湖心/河心），边缘过渡到 1 格。 */
        final int maxDepth;
        /** 岸线低频起伏的两个相位，让椭圆不那么规整。 */
        final double wobA, wobB;

        LakeSpec(long salt, boolean river, double cx, double cz, int rx, int rz, double angle, int length,
                 int waterY, int maxDepth) {
            this.salt = salt; this.river = river; this.cx = cx; this.cz = cz;
            this.rx = rx; this.rz = rz; this.angle = angle; this.length = length;
            this.waterY = waterY; this.maxDepth = maxDepth;
            this.wobA = ((salt >>> 8) & 1023L) / 1024.0D * TAU;
            this.wobB = ((salt >>> 20) & 1023L) / 1024.0D * TAU;
        }

        /** 归一化距离：0 在中心，1 在标准岸线（湖：带低频起伏的椭圆；河：沿轴向的带状）。 */
        double eAt(int x, int z) {
            double px = x + 0.5D - cx;
            double pz = z + 0.5D - cz;
            if (!river) {
                double ca = Math.cos(angle), sa = Math.sin(angle);
                double u = px * ca + pz * sa;
                double v = -px * sa + pz * ca;
                double e = (u * u) / (double) (rx * rx) + (v * v) / (double) (rz * rz);
                // 两段低频角向波动：长轴方向也略有鼓出/收窄，避免标准椭圆
                double ang = Math.atan2(v, u);
                double w = 1.0D + 0.12D * Math.sin(ang * 2.0D + wobA) + 0.07D * Math.sin(ang * 3.0D + wobB);
                return e / (w * w);
            }
            double dx = Math.cos(angle), dz = Math.sin(angle);
            double along = px * dx + pz * dz;
            double perp = -px * dz + pz * dx;
            double curve = Math.sin(along * 0.35D) * 1.5D;
            double v = perp - curve;
            return (v * v) / (double) (rx * rx);
        }

        boolean contains(int x, int z) {
            if (river) {
                double px = x + 0.5D - cx;
                double pz = z + 0.5D - cz;
                double dx = Math.cos(angle), dz = Math.sin(angle);
                double along = px * dx + pz * dz;
                if (Math.abs(along) > length * 0.5D + 1.0D) return false;
            }
            double e = eAt(x, z);
            double edge = (hash01(x, z, salt) - 0.5D) * 0.16D;
            return e <= 1.0D + edge;
        }

        /**
         * 盆形 + 旧版随机：以 maxDepth·sqrt(1-e) 为底，逐列随机起伏让盆底凹凸不光滑，
         * 内部再随机加一些 1~2 格的深坑；最后按岛体厚度封顶。
         */
        int depthAt(int x, int z, int thickness) {
            double e = Math.max(0.0D, Math.min(1.0D, eAt(x, z)));
            double t = Math.sqrt(1.0D - e);
            double base = 1.0D + (maxDepth - 1) * t;
            double jitter = (hash01(x, z, salt ^ 0x2F6A1C3D9B4E7081L) - 0.5D)
                * 2.6D * (0.30D + 0.70D * t);
            double rough = base + jitter;
            if (t > 0.25D && hash01(x, z, salt ^ 0x6B8D4A19E3C75F27L) < 0.12D) {
                rough += 1.0D + hash01(x, z, salt ^ 0x19C3E75A4B8D6F2DL) * 2.0D;
            }
            int depth = (int) Math.round(rough);
            return Math.max(1, Math.min(depth, Math.max(1, thickness)));
        }

        boolean near(int x, int z, int margin) {
            for (int dx = -margin; dx <= margin; dx++) {
                for (int dz = -margin; dz <= margin; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    if (contains(x + dx, z + dz)) return true;
                }
            }
            return false;
        }
    }

    private static final class IslandPlan {
        final long seed;
        final long salt;
        final int minGx, minGz, maxGx, maxGz;
        final int width, depth;
        final long[] mask;
        long[] patchMask;
        boolean selected;

        double cx, cz;
        double[] sectorR;
        double cutoff;
        double thickCutoff;

        boolean hill;
        double hillX, hillZ, hillR;
        int hillH;
        double hillPhase1, hillPhase2;
        CaveSpec[] caves = new CaveSpec[0];

        LakeSpec lake;
        long[] trees = new long[0];

        IslandPlan(long seed, long salt, int minGx, int minGz, int maxGx, int maxGz,
                   long[] mask, boolean selected) {
            this.seed = seed;
            this.salt = salt;
            this.minGx = minGx; this.minGz = minGz; this.maxGx = maxGx; this.maxGz = maxGz;
            this.width = maxGx - minGx + 1;
            this.depth = maxGz - minGz + 1;
            this.mask = mask;
            this.selected = selected;
        }

        boolean intersectsChunk(int chunkMinX, int chunkMinZ) {
            int bx0 = minGx * GRID;
            int bz0 = minGz * GRID;
            int bx1 = (maxGx + 1) * GRID - 1;
            int bz1 = (maxGz + 1) * GRID - 1;
            return bx0 <= chunkMinX + 15 && bx1 >= chunkMinX && bz0 <= chunkMinZ + 15 && bz1 >= chunkMinZ;
        }

        boolean maskAt(int gx, int gz) {
            int ix = gx - minGx;
            int iz = gz - minGz;
            if (ix < 0 || iz < 0 || ix >= width || iz >= depth) return false;
            int idx = ix + iz * width;
            return (mask[idx >>> 6] & (1L << (idx & 63))) != 0L;
        }

        boolean patchMaskAt(int gx, int gz) {
            if (patchMask == null) return false;
            int ix = gx - minGx;
            int iz = gz - minGz;
            if (ix < 0 || iz < 0 || ix >= width || iz >= depth) return false;
            int idx = ix + iz * width;
            return (patchMask[idx >>> 6] & (1L << (idx & 63))) != 0L;
        }

        double radiusAt(double dx, double dz) {
            if (sectorR == null) return 0.0D;
            double ang = Math.atan2(dz, dx);
            if (ang < 0.0D) ang += TAU;
            double f = ang / TAU * SECTORS;
            int i = (int) Math.floor(f);
            double frac = f - i;
            int i0 = Math.floorMod(i, SECTORS);
            int i1 = Math.floorMod(i + 1, SECTORS);
            return sectorR[i0] * (1.0D - frac) + sectorR[i1] * frac;
        }

        double normAt(int x, int z) {
            double dx = x + 0.5D - cx;
            double dz = z + 0.5D - cz;
            double r = Math.sqrt(dx * dx + dz * dz);
            double rs = radiusAt(dx, dz);
            if (rs <= 1.0E-4D) return 999.0D;
            return r / rs;
        }

        boolean isPatchColumn(int x, int z) {
            if (!selected) return false;
            int gx = Math.floorDiv(x, GRID);
            int gz = Math.floorDiv(z, GRID);
            boolean nearPatch = patchMaskAt(gx, gz)
                || patchMaskAt(gx + 1, gz) || patchMaskAt(gx - 1, gz)
                || patchMaskAt(gx, gz + 1) || patchMaskAt(gx, gz - 1);
            if (!nearPatch) return false;
            double t = normAt(x, z);
            double jitter = (hash01(x, z, salt ^ 0x2C1B3C6D57E0AA3L) - 0.5D) * 0.045D;
            return t <= cutoff + jitter;
        }

        boolean isThick(int x, int z) {
            double t = normAt(x, z);
            double jitter = (hash01(x, z, salt ^ 0x6A09E667F3BCC909L) - 0.5D) * 0.05D;
            return t <= thickCutoff + jitter;
        }

        int hillDelta(int x, int z) {
            if (!hill) return 0;
            double dx = x + 0.5D - hillX;
            double dz = z + 0.5D - hillZ;
            double d = Math.sqrt(dx * dx + dz * dz);
            double ang = Math.atan2(dz, dx);
            double mod = 1.0D + 0.16D * Math.sin(2.0D * ang + hillPhase1) + 0.10D * Math.sin(3.0D * ang + hillPhase2);
            if (mod < 0.65D) mod = 0.65D;
            double q = d / (hillR * mod);
            if (q >= 1.0D) return 0;
            double profile = 0.5D * (1.0D + Math.cos(Math.PI * q));
            // 顶部稍平缓、坡脚自然
            profile = profile * profile * (3.0D - 2.0D * profile);
            double fine = (hash01(x, z, salt ^ 0x4F1BBCDCBFA5405L) - 0.5D) * 0.7D;
            return Math.max(0, (int) Math.round(hillH * profile + fine * (q < 0.9D ? 1.0D : 0.0D)));
        }

        boolean hasCaves() {
            return caves != null && caves.length > 0;
        }

        boolean isCarved(int x, int y, int z) {
            if (caves == null || caves.length == 0) return false;
            double px = x + 0.5D, py = y + 0.5D, pz = z + 0.5D;
            for (CaveSpec c : caves) {
                if (c.carves(px, py, pz)) return true;
            }
            return false;
        }
    }

    public EndFungusFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    private static boolean isGround(BlockState state) {
        return state.is(Blocks.END_STONE) || CrimsonFungusStoneBlock.isFungusGround(state);
    }

    private static int findTopEndStone(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = SCAN_TOP; y >= level.getMinY() + 4; y--) {
            pos.set(x, y, z);
            if (level.getBlockState(pos).is(Blocks.END_STONE) && level.isEmptyBlock(pos.above())) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** 候选点距末地城结构包围盒 64 格内不生成绯菌系列。 */
    private static boolean nearEndCity(WorldGenLevel level, BlockPos pos) {
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                ChunkAccess chunk = level.getChunk(cx + dx, cz + dz, ChunkStatus.STRUCTURE_STARTS, false);
                if (chunk == null) continue;
                for (java.util.Map.Entry<Structure, StructureStart> entry : chunk.getAllStarts().entrySet()) {
                    if (!(entry.getKey() instanceof EndCityStructure)) continue;
                    BoundingBox box = entry.getValue().getBoundingBox();
                    if (box == null) continue;
                    double gx = Math.max(box.minX() - pos.getX(), Math.max(0, pos.getX() - box.maxX()));
                    double gz = Math.max(box.minZ() - pos.getZ(), Math.max(0, pos.getZ() - box.maxZ()));
                    if (gx * gx + gz * gz < 64.0D * 64.0D) return true;
                }
            }
        }
        return false;
    }

    /** 沿竖直方向测连续实心厚度（岛厚）。 */
    private static int columnThickness(WorldGenLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int n = 0;
        for (int yy = y; yy >= level.getMinY() + 2 && n < 64; yy--) {
            pos.set(x, yy, z);
            if (!isGround(level.getBlockState(pos))) break;
            n++;
        }
        return n;
    }

    private static boolean placeStone(WorldGenLevel level, int x, int z, BlockState stone) {
        int y = findTopEndStone(level, x, z);
        if (y == Integer.MIN_VALUE) return false;
        level.setBlock(new BlockPos(x, y, z), stone, 3);
        return true;
    }

    // ==================== 随机/哈希工具 ====================

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static double hash01(long x, long z, long salt) {
        long h = mix64(x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt);
        return (h >>> 11) * 0x1.0p-53;
    }

    private static long packGrid(int gx, int gz) {
        return ((long) gx << 32) ^ (gz & 0xffffffffL);
    }

    // ==================== 外岛岛屿计划 ====================

    /** 末地城选点：该位置所属外岛是否被抽中为原始绯菌群系。 */
    public static boolean isFungusIsland(long seed, ChunkGenerator gen, LevelHeightAccessor ha, RandomState rs, int x, int z) {
        if (Math.hypot(x, z) < MAIN_ISLAND_RADIUS) return false;
        return PrimordialFungusBiome.isSelected(seed, rs.sampler().erosion(),
            Math.floorDiv(x, GRID), Math.floorDiv(z, GRID));
    }

    private static IslandPlan getOrCreatePlan(long seed, ChunkGenerator gen, LevelHeightAccessor ha,
                                              RandomState rs, int startX, int startZ) {
        if (Math.hypot(startX, startZ) < MAIN_ISLAND_RADIUS) return null;
        PrimordialFungusBiome.Island sel = PrimordialFungusBiome.getIsland(seed, rs.sampler().erosion(),
            Math.floorDiv(startX, GRID), Math.floorDiv(startZ, GRID));
        if (sel == null || !sel.selected) return null;
        PlanKey key = new PlanKey(seed, sel.minGx, sel.minGz);
        IslandPlan existing = PLANS.get(key);
        if (existing != null) return existing;
        IslandPlan plan = buildPlan(seed, sel, gen, ha, rs);
        if (PLANS.size() > 12000) PLANS.clear();
        IslandPlan raced = PLANS.putIfAbsent(key, plan);
        return raced != null ? raced : plan;
    }

    private static IslandPlan buildPlan(long seed, PrimordialFungusBiome.Island sel,
                                        ChunkGenerator gen, LevelHeightAccessor ha, RandomState rs) {
        int minGx = sel.minGx, minGz = sel.minGz, maxGx = sel.maxGx, maxGz = sel.maxGz;
        int width = sel.width, depth = sel.depth;
        long[] mask = sel.mask;
        List<Long> cells = new ArrayList<>(sel.cells.length);
        for (long c : sel.cells) cells.add(c);
        long salt = seed ^ (((long) minGx * 0x9E3779B97F4A7C15L) ^ ((long) minGz * 0xC2B2AE3D27D4EB4FL)) ^ 0x3C6EF372FE94F82BL;
        IslandPlan plan = new IslandPlan(seed, salt, minGx, minGz, maxGx, maxGz, mask, true);

        RandomSource rng = RandomSource.create(seed ^ ((long) minGx * 341873128712L) ^ ((long) minGz * 132897987541L) ^ 0x5DEECE66DL);

        // 质心与各方向最远岛缘
        double sumX = 0.0D, sumZ = 0.0D;
        for (long c : cells) {
            int gx = (int) (c >> 32);
            int gz = (int) c;
            sumX += gx * GRID + GRID * 0.5D;
            sumZ += gz * GRID + GRID * 0.5D;
        }
        plan.cx = sumX / cells.size();
        plan.cz = sumZ / cells.size();
        double[] rmax = new double[SECTORS];
        int[] counts = new int[SECTORS];
        for (long c : cells) {
            int gx = (int) (c >> 32);
            int gz = (int) c;
            double dx = gx * GRID + GRID * 0.5D - plan.cx;
            double dz = gz * GRID + GRID * 0.5D - plan.cz;
            double r = Math.sqrt(dx * dx + dz * dz);
            double ang = Math.atan2(dz, dx);
            if (ang < 0.0D) ang += TAU;
            int s = (int) Math.floor(ang / TAU * SECTORS) % SECTORS;
            if (r > rmax[s]) rmax[s] = r;
            counts[s]++;
        }
        // 空扇区用邻近扇区半径补齐，避免出现 0 半径缺口
        for (int s = 0; s < SECTORS; s++) {
            if (rmax[s] > 1.0E-4D) continue;
            double best = 0.0D;
            for (int d = 1; d <= SECTORS / 2; d++) {
                double a = rmax[Math.floorMod(s - d, SECTORS)];
                double b = rmax[Math.floorMod(s + d, SECTORS)];
                if (a > 1.0E-4D || b > 1.0E-4D) {
                    best = Math.max(a, b);
                    break;
                }
            }
            rmax[s] = best;
        }
        plan.sectorR = rmax;

        // 按方案选取岛内 1/2~2/3 面积作为一整块贴岛形的绯菌地块
        double[] norms = new double[cells.size()];
        for (int i = 0; i < cells.size(); i++) {
            long c = cells.get(i);
            int gx = (int) (c >> 32);
            int gz = (int) c;
            double dx = gx * GRID + GRID * 0.5D - plan.cx;
            double dz = gz * GRID + GRID * 0.5D - plan.cz;
            double r = Math.sqrt(dx * dx + dz * dz);
            double rsector = plan.radiusAt(dx, dz);
            norms[i] = rsector <= 1.0E-4D ? 999.0D : r / rsector;
        }
        double[] sorted = norms.clone();
        Arrays.sort(sorted);
        double frac = 0.5D + rng.nextFloat() * 0.167D;
        int target = Math.max(1, Math.min(cells.size(), (int) Math.round(cells.size() * frac)));
        plan.cutoff = sorted[target - 1];
        if (plan.cutoff <= 1.0E-3D) plan.cutoff = 1.0E-3D;
        plan.thickCutoff = plan.cutoff * 0.62D;

        // 只保留与质心附近连通的内部格，确保地块是一整块而不是分散碎片
        double[] gridNorm = new double[width * depth];
        Arrays.fill(gridNorm, 2.0D);
        for (int i = 0; i < cells.size(); i++) {
            long c = cells.get(i);
            int gx = (int) (c >> 32);
            int gz = (int) c;
            gridNorm[(gx - minGx) + (gz - minGz) * width] = norms[i];
        }
        long[] patchMask = new long[Math.max(1, (width * depth + 63) / 64)];
        int centreIdx = 0;
        double bestNorm = Double.MAX_VALUE;
        for (int i = 0; i < cells.size(); i++) {
            if (norms[i] < bestNorm) {
                bestNorm = norms[i];
                centreIdx = i;
            }
        }
        ArrayDeque<Long> pq = new ArrayDeque<>();
        HashSet<Long> pseen = new HashSet<>();
        long cstart = cells.get(centreIdx);
        pq.add(cstart);
        pseen.add(cstart);
        List<Long> connectedCells = new ArrayList<>();
        int[][] dirs4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!pq.isEmpty()) {
            long cur = pq.poll();
            connectedCells.add(cur);
            int gx = (int) (cur >> 32);
            int gz = (int) cur;
            int idx = (gx - minGx) + (gz - minGz) * width;
            patchMask[idx >>> 6] |= 1L << (idx & 63);
            for (int[] d : dirs4) {
                int nx = gx + d[0];
                int nz = gz + d[1];
                int nix = nx - minGx;
                int niz = nz - minGz;
                if (nix < 0 || niz < 0 || nix >= width || niz >= depth) continue;
                int nidx = nix + niz * width;
                if (gridNorm[nidx] > plan.cutoff) continue;
                long nk = packGrid(nx, nz);
                if (pseen.add(nk)) pq.add(nk);
            }
        }
        plan.patchMask = patchMask;

        // 候选内部格（用于山丘/湖泊/黑木选点）
        List<Long> patchCells = connectedCells;
        List<Long> innerCells = new ArrayList<>();
        for (long c : connectedCells) {
            int gx = (int) (c >> 32);
            int gz = (int) c;
            double t = gridNorm[(gx - minGx) + (gz - minGz) * width];
            if (t <= plan.cutoff * 0.62D) innerCells.add(c);
        }
        if (innerCells.isEmpty()) innerCells = patchCells;

        // 小山丘
        if (rng.nextFloat() < 0.4F && !innerCells.isEmpty()) {
            plan.hill = true;
            long hc = innerCells.get(rng.nextInt(innerCells.size()));
            int hgx = (int) (hc >> 32);
            int hgz = (int) hc;
            plan.hillX = hgx * GRID + GRID * 0.5D;
            plan.hillZ = hgz * GRID + GRID * 0.5D;
            plan.hillR = 9.0D + rng.nextInt(10);
            plan.hillH = 6 + rng.nextInt(8);
            plan.hillPhase1 = rng.nextDouble() * TAU;
            plan.hillPhase2 = rng.nextDouble() * TAU;
            double baseTop = gen.getBaseHeight((int) Math.floor(plan.hillX), (int) Math.floor(plan.hillZ),
                Heightmap.Types.WORLD_SURFACE_WG, ha, rs) - 1.0D;

            if (rng.nextFloat() < 0.45F) {
                int caveCount = 1 + rng.nextInt(2);
                CaveSpec[] caveSpecs = new CaveSpec[caveCount];
                for (int i = 0; i < caveCount; i++) {
                    double ang = rng.nextDouble() * TAU;
                    double off = rng.nextDouble() * plan.hillR * 0.45D;
                    double ccx = plan.hillX + Math.cos(ang) * off;
                    double ccz = plan.hillZ + Math.sin(ang) * off;
                    double ccy = baseTop + 1.0D + plan.hillH * (0.28D + 0.30D * rng.nextDouble());
                    double crx = 2.2D + rng.nextDouble() * 2.8D;
                    double cry = 1.4D + rng.nextDouble() * 1.6D;
                    double crz = 2.2D + rng.nextDouble() * 2.8D;
                    double dir = rng.nextDouble() * TAU;
                    double outDist = plan.hillR * (0.98D + rng.nextDouble() * 0.12D);
                    double ox = plan.hillX + Math.cos(dir) * outDist;
                    double oz = plan.hillZ + Math.sin(dir) * outDist;
                    double oy = baseTop + 1.2D + rng.nextDouble() * 1.4D;
                    double tr = 1.1D + rng.nextDouble() * 0.9D;
                    caveSpecs[i] = new CaveSpec(ccx, ccy, ccz, crx, cry, crz, ox, oy, oz, tr);
                }
                plan.caves = caveSpecs;
            }
        }

        // 幕湖
        if (rng.nextFloat() < 0.6F && !patchCells.isEmpty()) {
            boolean river = rng.nextFloat() < 0.4F;
            int lrx, lrz, length;
            if (river) {
                length = 15 + rng.nextInt(26);
                int rad = 2 + rng.nextInt(4);
                lrx = rad;
                lrz = rad;
            } else {
                length = 0;
                // 湖做成偏河的椭圆：长轴 6~17，长宽比 1.5~2.8（随机朝向，岸线再做低频起伏）
                int major = 6 + rng.nextInt(12);
                double aspect = 1.5D + rng.nextDouble() * 1.3D;
                lrx = major;
                lrz = Math.max(3, (int) Math.round(major / aspect));
            }
            double angle = rng.nextDouble() * TAU;
            // 选一个离山丘足够远的岸/内圈位置
            List<Long> lakeCandidates = new ArrayList<>();
            for (long c : patchCells) {
                int gx = (int) (c >> 32);
                int gz = (int) c;
                double lx = gx * GRID + GRID * 0.5D;
                double lz = gz * GRID + GRID * 0.5D;
                if (plan.hill && Math.hypot(lx - plan.hillX, lz - plan.hillZ) < plan.hillR + Math.max(lrx, lrz) + 3.0D) continue;
                lakeCandidates.add(c);
            }
            if (!lakeCandidates.isEmpty()) {
                long lc = lakeCandidates.get(rng.nextInt(lakeCandidates.size()));
                int lgx = (int) (lc >> 32);
                int lgz = (int) lc;
                double lx = lgx * GRID + GRID * 0.5D;
                double lz = lgz * GRID + GRID * 0.5D;
                int maxDepth = river ? 2 + rng.nextInt(2) : 3 + rng.nextInt(3);
                int waterY = 0;
                if (!river) {
                    // 取湖岸圈内（椭圆外扩 3 格）最低地表再低 2 格作为固定水位，保证四周有岸、不溢流
                    int minH = Integer.MAX_VALUE;
                    int pad = 3;
                    double ca = Math.cos(angle), sa = Math.sin(angle);
                    int rad = lrx + pad;
                    for (int dx = -rad; dx <= rad; dx += 2) {
                        for (int dz = -rad; dz <= rad; dz += 2) {
                            double u = dx * ca + dz * sa;
                            double v = -dx * sa + dz * ca;
                            double ee = (u * u) / (double) (lrx * lrx)
                                + (v * v) / (double) (lrz * lrz);
                            if (ee > 1.15D) continue;
                            int h = gen.getBaseHeight((int) lx + dx, (int) lz + dz,
                                Heightmap.Types.WORLD_SURFACE_WG, ha, rs);
                            if (h > 0 && h < minH) minH = h;
                        }
                    }
                    if (minH == Integer.MAX_VALUE) minH = 64;
                    waterY = minH - 2;
                }
                plan.lake = new LakeSpec(salt ^ 0x51ED270B4A7F3D21L, river, lx, lz, lrx, lrz, angle, length,
                    waterY, maxDepth);
            }
        }

        // 黑木：岸边/普通位置少量树木
        int desiredTrees = 0;
        boolean nearLakePreferred = false;
        if (plan.lake != null && rng.nextFloat() < 0.8F) {
            desiredTrees = 1 + rng.nextInt(2);
            nearLakePreferred = true;
        } else if (rng.nextFloat() < 0.55F) {
            desiredTrees = 1 + rng.nextInt(2);
        }
        if (desiredTrees > 0) {
            List<Long> plantList = new ArrayList<>(patchCells);
            long[] chosen = new long[desiredTrees];
            int count = 0;
            for (int attempt = 0; attempt < desiredTrees * 20 && count < desiredTrees; attempt++) {
                if (plantList.isEmpty()) break;
                long c = plantList.get(rng.nextInt(plantList.size()));
                int gx = (int) (c >> 32);
                int gz = (int) c;
                int tx = gx * GRID + GRID / 2;
                int tz = gz * GRID + GRID / 2;
                if (plan.lake != null) {
                    if (plan.lake.contains(tx, tz)) continue;
                    if (nearLakePreferred && !plan.lake.near(tx, tz, 3)) continue;
                }
                boolean tooClose = false;
                for (int i = 0; i < count; i++) {
                    int px = (int) (chosen[i] >> 32);
                    int pz = (int) chosen[i];
                    if (Math.abs(px - tx) < 5 && Math.abs(pz - tz) < 5) {
                        tooClose = true;
                        break;
                    }
                }
                if (tooClose) continue;
                chosen[count++] = packGrid(tx, tz);
            }
            if (count > 0) plan.trees = Arrays.copyOf(chosen, count);
        }

        return plan;
    }

    // ==================== 特性入口 ====================

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        boolean mainIsland = Math.hypot(origin.getX(), origin.getZ()) < MAIN_ISLAND_RADIUS;
        if (mainIsland) {
            return placeMainIslandPatch(level, origin, random);
        }
        return placeOuterIslandPatch(context);
    }

    /** 主岛：保持原有分散小片。 */
    private boolean placeMainIslandPatch(WorldGenLevel level, BlockPos origin, RandomSource random) {
        if (random.nextFloat() > 0.06F) return false;
        if (findTopEndStone(level, origin.getX(), origin.getZ()) == Integer.MIN_VALUE) return false;
        if (nearEndCity(level, origin)) return false;
        int radius = 6 + random.nextInt(4);
        List<BlockPos> edge = new ArrayList<>();
        List<BlockPos> surface = new ArrayList<>();
        BlockState stone = EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState();
        BlockState fungus = EndReverie.CRIMSON_FUNGUS_BLOCK.get().defaultBlockState();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > radius - 0.75D + random.nextFloat() * 1.5D) continue;
                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;
                int y = findTopEndStone(level, x, z);
                if (y == Integer.MIN_VALUE) continue;
                BlockPos pos = new BlockPos(x, y, z);
                level.setBlock(pos, stone, 3);
                if (level.isEmptyBlock(pos.above())) surface.add(pos.immutable());
                if (dist > radius - 2.0D) edge.add(pos);
                if (random.nextFloat() < 0.008F && level.isEmptyBlock(pos.above())) {
                    level.setBlock(pos.above(), fungus, 3);
                }
            }
        }
        mergeNearbyPatches(level, origin, stone, random);
        // 绯菌地块上少量长出黑木：只从当前区块内的地表格种，避免树冠跨出写入半径
        int chunkMinX = origin.getX() & ~15;
        int chunkMinZ = origin.getZ() & ~15;
        List<BlockPos> localSurface = new ArrayList<>();
        for (BlockPos p : surface) {
            if (p.getX() >= chunkMinX && p.getX() < chunkMinX + 16
                && p.getZ() >= chunkMinZ && p.getZ() < chunkMinZ + 16) {
                localSurface.add(p);
            }
        }
        if (!localSurface.isEmpty() && random.nextFloat() < 0.22F) {
            plantTrees(level, localSurface, random, 1, new ArrayList<>());
        }
        return true;
    }

    /** 外岛：每块只处理自己区块内的列，由跨区块共享的岛屿计划决定几何形状。 */
    private boolean placeOuterIslandPatch(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        int chunkMinX = origin.getX() & ~15;
        int chunkMinZ = origin.getZ() & ~15;
        long seed = level.getSeed();
        ServerLevel server = level.getLevel();
        ChunkGenerator gen = context.chunkGenerator();
        RandomState rs = server.getChunkSource().randomState();

        // 快速跳过纯虚空区块
        boolean hasLand = false;
        for (int sx = 0; sx < 16 && !hasLand; sx += 4) {
            for (int sz = 0; sz < 16; sz += 4) {
                if (level.getHeight(Heightmap.Types.WORLD_SURFACE, chunkMinX + sx + 2, chunkMinZ + sz + 2) > LAND_MIN_Y) {
                    hasLand = true;
                    break;
                }
            }
        }
        if (!hasLand) return false;

        List<IslandPlan> plans = new ArrayList<>();
        for (IslandPlan p : PLANS.values()) {
            if (p.intersectsChunk(chunkMinX, chunkMinZ)) addUnique(plans, p);
        }

        int gx0 = Math.floorDiv(chunkMinX, GRID);
        int gx1 = Math.floorDiv(chunkMinX + 15, GRID);
        int gz0 = Math.floorDiv(chunkMinZ, GRID);
        int gz1 = Math.floorDiv(chunkMinZ + 15, GRID);
        for (int gx = gx0; gx <= gx1; gx++) {
            for (int gz = gz0; gz <= gz1; gz++) {
                int wx = gx * GRID + GRID / 2;
                int wz = gz * GRID + GRID / 2;
                if (level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) <= LAND_MIN_Y) continue;
                boolean covered = false;
                for (IslandPlan p : plans) {
                    if (p.maskAt(gx, gz)) {
                        covered = true;
                        break;
                    }
                }
                if (covered) continue;
                IslandPlan p = getOrCreatePlan(seed, gen, level, rs, wx, wz);
                if (p != null) addUnique(plans, p);
            }
        }
        if (plans.isEmpty()) return false;

        boolean any = false;
        for (int x = chunkMinX; x < chunkMinX + 16; x++) {
            for (int z = chunkMinZ; z < chunkMinZ + 16; z++) {
                IslandPlan plan = null;
                for (IslandPlan p : plans) {
                    if (p.selected && p.isPatchColumn(x, z)) {
                        plan = p;
                        break;
                    }
                }
                if (plan == null) continue;
                int topY = findTopEndStone(level, x, z);
                if (topY == Integer.MIN_VALUE) continue;
                applyOuterColumn(level, plan, x, z, topY);
                any = true;
            }
        }

        // 只在树根所在区块种树，避免同棵树被多个区块重复种
        for (IslandPlan p : plans) {
            if (!p.selected || p.trees.length == 0) continue;
            for (long tree : p.trees) {
                int tx = (int) (tree >> 32);
                int tz = (int) tree;
                if (tx < chunkMinX || tx >= chunkMinX + 16 || tz < chunkMinZ || tz >= chunkMinZ + 16) continue;
                int ty = findTreeGround(level, tx, tz);
                if (ty == Integer.MIN_VALUE) continue;
                RandomSource tr = RandomSource.create(seed ^ mix64(((long) tx << 32) ^ (tz & 0xffffffffL)) ^ 0x51ED270BFL);
                if (BlackwoodTreeFeature.grow(level, new BlockPos(tx, ty + 1, tz), tr, true)) any = true;
            }
        }
        return any;
    }

    private static void addUnique(List<IslandPlan> list, IslandPlan p) {
        for (IslandPlan q : list) if (q == p) return;
        list.add(p);
    }

    private static void applyOuterColumn(WorldGenLevel level, IslandPlan plan, int x, int z, int topY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState outer = EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState();
        BlockState thick = EndReverie.THICK_CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState();

        if (plan.lake != null && plan.lake.contains(x, z)) {
            int thickness = Math.max(1, columnThickness(level, x, topY, z));
            BlockState mo = EndReverie.MO_FLUID_BLOCK.get().defaultBlockState();
            if (plan.lake.river) {
                // 河：贴着当地地表下切，河道中心深、两岸浅（盆形），水量深度不超过岛体厚度
                int depth = plan.lake.depthAt(x, z, thickness);
                for (int y = topY; y >= Math.max(level.getMinY(), topY - depth + 1); y--) {
                    pos.set(x, y, z);
                    BlockState bs = level.getBlockState(pos);
                    if (y != topY && bs.isAir()) break;
                    level.setBlock(pos, mo, 3);
                }
            } else {
                // 湖：固定水平面 waterY，水面以上挖空、水面以下平滑盆形填充
                int waterY = plan.lake.waterY;
                int above = topY - waterY;
                int available = thickness - Math.max(0, above);
                if (available >= 1) {
                    int depth = plan.lake.depthAt(x, z, available);
                    for (int y = topY; y > waterY; y--) {
                        pos.set(x, y, z);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                    int floorY = Math.max(level.getMinY(), waterY - depth + 1);
                    for (int y = waterY; y >= floorY; y--) {
                        pos.set(x, y, z);
                        level.setBlock(pos, mo, 3);
                    }
                }
            }
            return;
        }

        int dh = plan.hillDelta(x, z);
        int capY = topY + dh;
        boolean openTop = false;
        if (dh > 0) {
            BlockState stone = Blocks.END_STONE.defaultBlockState();
            for (int y = topY + 1; y <= capY; y++) {
                pos.set(x, y, z);
                level.setBlock(pos, stone, 3);
            }
            if (plan.hasCaves()) {
                BlockState air = Blocks.AIR.defaultBlockState();
                for (int y = topY + 1; y <= capY; y++) {
                    if (plan.isCarved(x, y, z)) {
                        if (y == capY) openTop = true;
                        pos.set(x, y, z);
                        level.setBlock(pos, air, 3);
                    }
                }
            }
        }

        if (!openTop) {
            pos.set(x, capY, z);
            level.setBlock(pos, plan.isThick(x, z) ? thick : outer, 3);
        }

        // 地表稀疏绯菌植被（幕湖旁会转成睡菌）
        BlockPos above = new BlockPos(x, capY + 1, z);
        if (!openTop && level.isEmptyBlock(above)) {
            if (hash01(x, z, plan.salt ^ 0x7A3D91C5E2B4680FL) < 0.008D) {
                BlockState plant = (plan.lake != null && plan.lake.near(x, z, 2))
                    ? EndReverie.SLEEPING_FUNGUS_BLOCK.get().defaultBlockState()
                    : EndReverie.CRIMSON_FUNGUS_BLOCK.get().defaultBlockState();
                level.setBlock(above, plant, 3);
            }
        }
    }

    private static int findTreeGround(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = SCAN_TOP; y >= level.getMinY() + 4; y--) {
            pos.set(x, y, z);
            BlockState s = level.getBlockState(pos);
            if (s.isAir()) continue;
            if (CrimsonFungusStoneBlock.isFungusGround(s) && level.isEmptyBlock(pos.above())) return y;
            return Integer.MIN_VALUE;
        }
        return Integer.MIN_VALUE;
    }

    /** 搜索附近已有绯菌岩，沿连线补 2 格宽的绯菌岩带（仅主岛小片使用）。 */
    private static void mergeNearbyPatches(WorldGenLevel level, BlockPos origin, BlockState stone, RandomSource random) {
        BlockPos nearest = null;
        double bestDist = MERGE_SEARCH * MERGE_SEARCH;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -MERGE_SEARCH; dx <= MERGE_SEARCH; dx++) {
            for (int dz = -MERGE_SEARCH; dz <= MERGE_SEARCH; dz++) {
                if (dx == 0 && dz == 0) continue;
                double d2 = dx * dx + dz * dz;
                if (d2 > bestDist || d2 < 36.0D) continue;
                int y = findTopEndStone(level, origin.getX() + dx, origin.getZ() + dz);
                if (y == Integer.MIN_VALUE) continue;
                cursor.set(origin.getX() + dx, y, origin.getZ() + dz);
                if (CrimsonFungusStoneBlock.isFungusGround(level.getBlockState(cursor))) {
                    bestDist = d2;
                    nearest = cursor.immutable();
                }
            }
        }
        if (nearest == null) return;
        int steps = (int) Math.sqrt(bestDist) * 2;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            int x = (int) Math.round(origin.getX() + (nearest.getX() - origin.getX()) * t);
            int z = (int) Math.round(origin.getZ() + (nearest.getZ() - origin.getZ()) * t);
            for (int w = -1; w <= 1; w++) {
                if (random.nextFloat() < 0.2F) continue;
                placeStone(level, x + w, z - w, stone);
            }
        }
    }

    /** 沿绯菌地表随机选点种黑木，彼此间隔至少 5 格（仅主岛小片使用）。 */
    private static void plantTrees(WorldGenLevel level, List<BlockPos> candidates, RandomSource random,
                                   int desired, List<BlockPos> planted) {
        int count = 0;
        for (int attempt = 0; attempt < desired * 16 && count < desired; attempt++) {
            BlockPos ground = candidates.get(random.nextInt(candidates.size()));
            if (!level.isEmptyBlock(ground.above())) continue;
            if (!BlackwoodTreeFeature.isSoil(level.getBlockState(ground), true)) continue;
            boolean tooClose = false;
            for (BlockPos p : planted) {
                if (Math.abs(p.getX() - ground.getX()) < 5 && Math.abs(p.getZ() - ground.getZ()) < 5) {
                    tooClose = true;
                    break;
                }
            }
            if (tooClose) continue;
            if (BlackwoodTreeFeature.grow(level, ground.above(), random, true)) {
                planted.add(ground.immutable());
                count++;
            }
        }
    }
}
