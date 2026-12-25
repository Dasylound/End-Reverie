package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * 末地绯菌岩与幕湖生成：
 * - 绯菌岩只替换表层末地石的最上层，主岛约 1/20、外岛约 1/3，必定成片、团块较大；
 * - 绯菌在绯菌岩上少量出现，不主动增殖；
 * - 外岛绯菌岩团块边缘有概率刷幕湖，深度随机，最深可贯通至最底固体方块（通到虚空）。
 */
public class EndFungusFeature extends Feature<NoneFeatureConfiguration> {
    /** 主岛判定半径：距世界原点小于该值视为主岛。 */
    private static final double MAIN_ISLAND_RADIUS = 600.0D;
    private static final int SCAN_TOP = 128;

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

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        boolean mainIsland = Math.hypot(origin.getX(), origin.getZ()) < MAIN_ISLAND_RADIUS;
        // 主岛约 1/20 覆盖、外岛约 1/3 覆盖，团块大小不同
        if (mainIsland && random.nextFloat() > 0.45F) return false;
        int radius = mainIsland ? 5 + random.nextInt(4) : 8 + random.nextInt(7);
        if (findTopEndStone(level, origin.getX(), origin.getZ()) == Integer.MIN_VALUE) return false;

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
                if (random.nextFloat() < 0.06F && level.isEmptyBlock(pos.above())) {
                    level.setBlock(pos.above(), fungus, 3);
                }
            }
        }
        // 非主导岛的绯菌岩区域边缘有概率刷新幕湖
        if (!mainIsland && !edge.isEmpty() && random.nextFloat() < 0.25F) {
            generateMuLake(level, edge.get(random.nextInt(edge.size())), random);
        }
        return true;
    }

    private static void generateMuLake(WorldGenLevel level, BlockPos center, RandomSource random) {
        int lakeRadius = 2 + random.nextInt(4);
        int topY = center.getY();
        // 15% 概率贯通至最底固体方块，其余为随机深度
        boolean toVoid = random.nextFloat() < 0.15F;
        int bottomY = toVoid
            ? level.getMinY()
            : Math.max(level.getMinY(), topY - (10 + random.nextInt(50)));
        BlockState mu = EndReverie.MU_FLUID_BLOCK.get().defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -lakeRadius; dx <= lakeRadius; dx++) {
            for (int dz = -lakeRadius; dz <= lakeRadius; dz++) {
                if (dx * dx + dz * dz > lakeRadius * lakeRadius + random.nextInt(2)) continue;
                for (int y = topY; y >= bottomY; y--) {
                    pos.set(center.getX() + dx, y, center.getZ() + dz);
                    level.setBlock(pos, mu, 3);
                    // 湖面上方若残留绯菌，转为睡菌
                    if (y == topY && level.getBlockState(pos.above()).is(EndReverie.CRIMSON_FUNGUS_BLOCK.get())) {
                        level.setBlock(pos.above(), EndReverie.SLEEPING_FUNGUS_BLOCK.get().defaultBlockState(), 3);
                    }
                }
            }
        }
        // 湖边 2 格内的绯菌一并转为睡菌
        int scan = lakeRadius + 2;
        for (int dx = -scan; dx <= scan; dx++) {
            for (int dz = -scan; dz <= scan; dz++) {
                for (int y = topY - 1; y <= topY + 2; y++) {
                    pos.set(center.getX() + dx, y, center.getZ() + dz);
                    if (level.getBlockState(pos).is(EndReverie.CRIMSON_FUNGUS_BLOCK.get())) {
                        level.setBlock(pos, EndReverie.SLEEPING_FUNGUS_BLOCK.get().defaultBlockState(), 3);
                    }
                }
            }
        }
    }
}
