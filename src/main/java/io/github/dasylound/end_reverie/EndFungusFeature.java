package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;

import java.util.ArrayList;
import java.util.List;

/**
 * 末地绯菌岩与幕湖生成：
 * - 主岛不变：约 1/20 概率、半径 6~9 的分散小片；
 * - 外岛按 96 格确定性网格判定：每格 1/3 概率出现一大片绯菌区域，覆盖该岛面积的 1/2~2/3；
 * - 区域内围为厚绯菌岩（表面全覆、侧面更厚），外圈为普通绯菌岩；
 * - 外岛绯菌区域边缘有较高概率刷幕湖，面积上限很大、深度随机且最大接近岛厚。
 */
public class EndFungusFeature extends Feature<NoneFeatureConfiguration> {
    private static final double MAIN_ISLAND_RADIUS = 600.0D;
    private static final int SCAN_TOP = 128;
    private static final int MERGE_SEARCH = 14;
    /** 外岛按 96 格一格做确定性区域判定，保证同一岛内多个区块得到同一结果。 */
    private static final int ISLAND_CELL = 96;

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

    /** 确定性判断某坐标是否落在外岛绯菌大区域内，供末地城选点避开绯菌区。 */
    public static boolean wouldFungusOccur(long seed, int x, int z) {
        if (Math.hypot(x, z) < MAIN_ISLAND_RADIUS) return false;
        int cellX = Math.floorDiv(x, ISLAND_CELL);
        int cellZ = Math.floorDiv(z, ISLAND_CELL);
        RandomSource cellRand = RandomSource.create(seed
            ^ (cellX * 341873128712L) ^ (cellZ * 132897987541L));
        if (cellRand.nextFloat() >= 1.0F / 3.0F) return false;
        int centerX = cellX * ISLAND_CELL + ISLAND_CELL / 2 + cellRand.nextInt(25) - 12;
        int centerZ = cellZ * ISLAND_CELL + ISLAND_CELL / 2 + cellRand.nextInt(25) - 12;
        return Math.hypot(x - centerX, z - centerZ) < 40.0D;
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

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        boolean mainIsland = Math.hypot(origin.getX(), origin.getZ()) < MAIN_ISLAND_RADIUS;
        if (mainIsland) {
            return placeMainIslandPatch(level, origin, random);
        }
        return placeOuterIslandPatch(level, origin, random);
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
        // 绯菌地块上少量长出黑木
        if (!surface.isEmpty() && random.nextFloat() < 0.22F) {
            plantTrees(level, surface, random, 1, new ArrayList<>());
        }
        return true;
    }

    /** 外岛：按确定性网格 1/3 概率铺占岛面积 1/2~2/3 的大片绯菌区，内围为厚绯菌岩。 */
    private boolean placeOuterIslandPatch(WorldGenLevel level, BlockPos origin, RandomSource random) {
        int cellX = Math.floorDiv(origin.getX(), ISLAND_CELL);
        int cellZ = Math.floorDiv(origin.getZ(), ISLAND_CELL);
        // 每个格子只在中心所在区块铺一次，避免同岛重复生成
        int repChunkX = (cellX * ISLAND_CELL + ISLAND_CELL / 2) >> 4;
        int repChunkZ = (cellZ * ISLAND_CELL + ISLAND_CELL / 2) >> 4;
        if ((origin.getX() >> 4) != repChunkX || (origin.getZ() >> 4) != repChunkZ) return false;
        RandomSource cellRand = RandomSource.create(level.getSeed()
            ^ (cellX * 341873128712L) ^ (cellZ * 132897987541L));
        if (cellRand.nextFloat() >= 1.0F / 3.0F) return false;

        int centerX = cellX * ISLAND_CELL + ISLAND_CELL / 2 + cellRand.nextInt(25) - 12;
        int centerZ = cellZ * ISLAND_CELL + ISLAND_CELL / 2 + cellRand.nextInt(25) - 12;
        int centerY = findTopEndStone(level, centerX, centerZ);
        if (centerY == Integer.MIN_VALUE) return false;
        BlockPos center = new BlockPos(centerX, centerY, centerZ);
        if (nearEndCity(level, center)) return false;

        // 粗采样估算该岛半径：有效地表方块的最远水平距离
        double islandR = 0.0D;
        for (int dx = -ISLAND_CELL / 2; dx <= ISLAND_CELL / 2; dx += 4) {
            for (int dz = -ISLAND_CELL / 2; dz <= ISLAND_CELL / 2; dz += 4) {
                int y = findTopEndStone(level, centerX + dx, centerZ + dz);
                if (y != Integer.MIN_VALUE) {
                    islandR = Math.max(islandR, Math.hypot(dx, dz));
                }
            }
        }
        if (islandR < 6.0D) return false;
        // 面积占岛 1/2~2/3 -> 半径比 sqrt(0.5..0.667)
        double patchR = islandR * Math.sqrt(0.5D + cellRand.nextFloat() / 6.0D);
        double innerR = patchR * 0.55D;
        BlockState outer = EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState();
        BlockState thick = EndReverie.THICK_CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState();
        BlockState fungus = EndReverie.CRIMSON_FUNGUS_BLOCK.get().defaultBlockState();
        List<BlockPos> edge = new ArrayList<>();
        List<BlockPos> surface = new ArrayList<>();
        int r = (int) Math.ceil(patchR) + 2;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > patchR - 0.75D + random.nextFloat() * 1.5D) continue;
                int x = centerX + dx;
                int z = centerZ + dz;
                int y = findTopEndStone(level, x, z);
                if (y == Integer.MIN_VALUE) continue;
                BlockPos pos = new BlockPos(x, y, z);
                level.setBlock(pos, dist < innerR + random.nextFloat() * 2.0D ? thick : outer, 3);
                if (level.isEmptyBlock(pos.above())) surface.add(pos.immutable());
                if (dist > patchR - 2.0D) edge.add(pos);
                if (random.nextFloat() < 0.008F && level.isEmptyBlock(pos.above())) {
                    level.setBlock(pos.above(), fungus, 3);
                }
            }
        }

        // 面积上限很大、深度随机且最大接近岛厚的幕湖
        List<BlockPos> lakeTops = new ArrayList<>();
        if (!edge.isEmpty() && random.nextFloat() < 0.6F) {
            int islandThickness = columnThickness(level, centerX, centerY, centerZ);
            lakeTops = generateMoLake(level, edge.get(random.nextInt(edge.size())), random, Math.max(4, islandThickness));
        }

        // 绯菌地块上少量长出黑木；幕湖边长出的更多一点点
        if (!surface.isEmpty()) {
            List<BlockPos> planted = new ArrayList<>();
            if (random.nextFloat() < 0.55F) {
                plantTrees(level, surface, random, 1 + random.nextInt(2), planted);
            }
            if (!lakeTops.isEmpty()) {
                List<BlockPos> lakeside = collectLakeside(surface, lakeTops);
                if (!lakeside.isEmpty() && random.nextFloat() < 0.8F) {
                    plantTrees(level, lakeside, random, 1 + random.nextInt(2), planted);
                }
            }
        }
        return true;
    }

    /** 搜索附近已有绯菌岩，沿连线补 2 格宽的绯菌岩带，让相近区域长在一起。 */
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

    /** 幕湖：湖或小河；半径上限大，深度每列随机 1..岛厚。 */
    private static List<BlockPos> generateMoLake(WorldGenLevel level, BlockPos center, RandomSource random, int islandThickness) {
        boolean river = random.nextFloat() < 0.4F;
        int length = river ? 15 + random.nextInt(26) : 0;
        int radiusX = river ? 2 + random.nextInt(4) : 4 + random.nextInt(15);
        int radiusZ = river ? 2 + random.nextInt(4) : 4 + random.nextInt(15);
        double angle = random.nextDouble() * Math.PI * 2.0D;
        int topY = center.getY();
        BlockState mo = EndReverie.MO_FLUID_BLOCK.get().defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BlockPos> filled = new ArrayList<>();

        for (int step = -(length / 2); step <= (length / 2); step++) {
            double cx = center.getX() + (river ? Math.cos(angle) * step : 0);
            double cz = center.getZ() + (river ? Math.sin(angle) * step : 0);
            if (river) {
                cx += Math.cos(angle + Math.PI * 0.5) * Math.sin(step * 0.35D) * 1.5D;
                cz += Math.sin(angle + Math.PI * 0.5) * Math.sin(step * 0.35D) * 1.5D;
            }
            for (int dx = -radiusX; dx <= radiusX; dx++) {
                for (int dz = -radiusZ; dz <= radiusZ; dz++) {
                    double ellipse = (dx * dx) / (double) (radiusX * radiusX)
                        + (dz * dz) / (double) (radiusZ * radiusZ);
                    if (ellipse > 1.0D + random.nextFloat() * 0.15D) continue;
                    int x = (int) Math.round(cx) + dx;
                    int z = (int) Math.round(cz) + dz;
                    int thick = columnThickness(level, x, topY, z);
                    int maxDepth = Math.max(1, Math.min(islandThickness, thick));
                    int depth = 1 + random.nextInt(maxDepth);
                    for (int y = topY; y >= Math.max(level.getMinY(), topY - depth); y--) {
                        pos.set(x, y, z);
                        BlockState bs = level.getBlockState(pos);
                        if (bs.isAir() && y != topY) break;
                        if (bs.is(Blocks.END_STONE) || CrimsonFungusStoneBlock.isFungusGround(bs) || y == topY) {
                            level.setBlock(pos, mo, 3);
                        }
                    }
                    filled.add(new BlockPos(x, topY, z));
                }
            }
        }
        // 与幕相连的绯菌转化为睡菌
        for (BlockPos p : filled) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = -1; dy <= 2; dy++) {
                        pos.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
                        if (level.getBlockState(pos).is(EndReverie.CRIMSON_FUNGUS_BLOCK.get())) {
                            level.setBlock(pos, EndReverie.SLEEPING_FUNGUS_BLOCK.get().defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
        return filled;
    }

    /** 沿绯菌地表随机选点种黑木，彼此间隔至少 5 格；返回是否成功写入列表。 */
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

    /** 从绯菌地表候选点中筛出幕湖岸旁（水平 1~3 格内有湖水的顶部）的位置。 */
    private static List<BlockPos> collectLakeside(List<BlockPos> surface, List<BlockPos> lakeTops) {
        java.util.Set<Long> lakeXZ = new java.util.HashSet<>();
        for (BlockPos p : lakeTops) {
            lakeXZ.add(packXZ(p.getX(), p.getZ()));
        }
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : surface) {
            boolean near = false;
            for (int dx = -3; dx <= 3 && !near; dx++) {
                for (int dz = -3; dz <= 3 && !near; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    if (lakeXZ.contains(packXZ(p.getX() + dx, p.getZ() + dz))) near = true;
                }
            }
            if (near) out.add(p);
        }
        return out;
    }

    private static long packXZ(int x, int z) {
        return (((long) x) << 32) ^ (z & 0xffffffffL);
    }
}
