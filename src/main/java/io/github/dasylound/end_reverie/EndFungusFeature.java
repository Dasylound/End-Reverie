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
 * - 绯菌岩只替换表层末地石的最上层（像草方块一样是一层覆层），主岛约 1/20、外岛约 1/3，成片；
 * - 距离较近的绯菌区域会连成一片；
 * - 绯菌在绯菌岩上很少出现，不主动增殖；
 * - 外岛绯菌岩边缘有概率刷幕湖（湖或小河），深度随机最浅 1 格，极少数贯通至最底固体方块。
 */
public class EndFungusFeature extends Feature<NoneFeatureConfiguration> {
    /** 主岛判定半径：距世界原点小于该值视为主岛。 */
    private static final double MAIN_ISLAND_RADIUS = 600.0D;
    private static final int SCAN_TOP = 128;
    /** 邻近绯菌区域融合的搜索半径。 */
    private static final int MERGE_SEARCH = 14;

    public EndFungusFeature() {
        super(NoneFeatureConfiguration.CODEC);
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

    /** 在表层末地石上铺一格绯菌岩，返回是否成功。 */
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
        // 主岛约 1/20 覆盖、外岛约 1/3 覆盖
        if (random.nextFloat() > (mainIsland ? 0.06F : 0.18F)) return false;
        if (findTopEndStone(level, origin.getX(), origin.getZ()) == Integer.MIN_VALUE) return false;
        if (nearEndCity(level, origin)) return false; // 绯菌系列与末地城加建区域互斥

        int radius = mainIsland ? 6 + random.nextInt(4) : 10 + random.nextInt(7);
        List<BlockPos> edge = new ArrayList<>();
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
                if (dist > radius - 2.0D) edge.add(pos);
                // 绯菌大幅减少：仅约 0.8% 的绯菌岩上长出一株
                if (random.nextFloat() < 0.008F && level.isEmptyBlock(pos.above())) {
                    level.setBlock(pos.above(), fungus, 3);
                }
            }
        }

        // 距离较近的已有绯菌区域与本团块连成一片
        mergeNearbyPatches(level, origin, stone, random);

        // 非主导岛的绯菌岩区域边缘有概率刷幕湖 / 幕河
        if (!mainIsland && !edge.isEmpty() && random.nextFloat() < 0.25F) {
            generateMoLake(level, edge.get(random.nextInt(edge.size())), random);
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
                if (level.getBlockState(cursor).is(EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get())) {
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

    /** 幕湖：湖形或小河形；深度随机，最浅 1 格，极少数贯通至最底固体方块。 */
    private static void generateMoLake(WorldGenLevel level, BlockPos center, RandomSource random) {
        boolean river = random.nextFloat() < 0.4F;
        int length = river ? 10 + random.nextInt(15) : 0;
        int radiusX = river ? 1 + random.nextInt(2) : 2 + random.nextInt(4);
        int radiusZ = river ? 1 + random.nextInt(2) : 2 + random.nextInt(4);
        double angle = random.nextDouble() * Math.PI * 2.0D;
        int topY = center.getY();
        // 深度：最浅 1 格；仅 3% 极限情况贯通到世界最底
        boolean toVoid = random.nextFloat() < 0.03F;
        BlockState mo = EndReverie.MO_FLUID_BLOCK.get().defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BlockPos> filled = new ArrayList<>();

        for (int step = -(length / 2); step <= (length / 2); step++) {
            double cx = center.getX() + (river ? Math.cos(angle) * step : 0);
            double cz = center.getZ() + (river ? Math.sin(angle) * step : 0);
            // 小河带轻微弯曲
            if (river) {
                cx += Math.cos(angle + Math.PI * 0.5) * Math.sin(step * 0.35D) * 1.5D;
                cz += Math.sin(angle + Math.PI * 0.5) * Math.sin(step * 0.35D) * 1.5D;
            }
            for (int dx = -radiusX; dx <= radiusX; dx++) {
                for (int dz = -radiusZ; dz <= radiusZ; dz++) {
                    if (!river && dx * dx + dz * dz > radiusX * radiusZ + random.nextInt(2)) continue;
                    if (river && dx * dx + dz * dz > radiusX * radiusZ + 1) continue;
                    int x = (int) Math.round(cx) + dx;
                    int z = (int) Math.round(cz) + dz;
                    int depth = toVoid ? level.getMinY() : topY - (1 + random.nextInt(12));
                    for (int y = topY; y >= Math.max(level.getMinY(), depth); y--) {
                        pos.set(x, y, z);
                        if (level.getBlockState(pos).is(Blocks.END_STONE)
                            || level.getBlockState(pos).is(EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get())
                            || y == topY) {
                            level.setBlock(pos, mo, 3);
                        }
                    }
                    filled.add(new BlockPos(x, topY, z));
                }
            }
        }
        // 与幕相连的绯菌岩上的绯菌转化为睡菌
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
    }
}
