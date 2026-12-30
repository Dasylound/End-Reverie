package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * 地狱铁矿：只在地狱的岩浆湖中生成，不会出现在陆地、洞窟或主世界/末地。
 *
 * 判定「岩浆湖」而非零散岩浆：
 * 1. 目标格必须是静止的岩浆源（LEVEL=0）；
 * 2. 同层 5×5 范围内至少 12 格岩浆源，说明是一片够宽的湖面；
 * 3. 附近 9×9、上下三层内至少有 8 格实心岩岸，排除远离陆地的岩浆海深处；
 * 4. 向下最多 4 格能探到实心湖底，湖深不超过 4 格，矿石贴着湖底与湖面生长。
 *
 * 配合 placed_feature 的 rarity_filter 与类内 50% 成功率，刷新概率偏低；
 * 矿簇 2~5 格，最高一块露出湖面，方便玩家在岩浆中辨认与开采。
 */
public class NetherIronOreFeature extends Feature<NoneFeatureConfiguration> {
    private static final int LAKE_MIN = 12;       // 5×5 内岩浆源最低数量
    private static final int SHORE_MIN = 8;       // 9×9×3 内实心湖岸最低数量
    private static final int MAX_LAKE_DEPTH = 4;  // 湖面到湖底的最大深度
    private static final int MAX_CLUSTER = 5;

    public NetherIronOreFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        LevelAccessor level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();

        // 额外稀疏化：即便 biome_modifier 触发了，也只有一半概率真正去找湖
        if (random.nextFloat() > 0.5F) return false;

        for (int attempt = 0; attempt < 10; attempt++) {
            int dx = random.nextInt(9) - 4;
            int dz = random.nextInt(9) - 4;
            int dy = random.nextInt(5) - 2;
            BlockPos probe = origin.offset(dx, dy, dz);
            if (!isLavaSource(level, probe)) continue;

            int topY = findLakeTop(level, probe, MAX_LAKE_DEPTH);
            if (topY < 0) continue;
            BlockPos surface = new BlockPos(probe.getX(), topY, probe.getZ());
            if (!isLakeSurface(level, surface)) continue;

            int bedY = findLakeBed(level, surface, MAX_LAKE_DEPTH);
            if (bedY < 0 || topY - bedY > MAX_LAKE_DEPTH) continue;

            if (growCluster(level, surface, bedY, random)) return true;
        }
        return false;
    }

    private static boolean isLavaSource(LevelAccessor level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.LAVA) && state.getValue(BlockStateProperties.LEVEL) == 0;
    }

    /** 实心湖岸/湖底：非空气、非流体、可碰撞的固体岩石。 */
    private static boolean isSolidRock(LevelAccessor level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && state.getFluidState().isEmpty() && state.isSolid();
    }

    /** 向上找出连续岩浆的湖面高度；若向上超过 maxUp 仍是岩浆，说明处于岩浆海深处，跳过。 */
    private static int findLakeTop(LevelAccessor level, BlockPos probe, int maxUp) {
        int y = probe.getY();
        for (int up = 1; up <= maxUp; up++) {
            if (!isLavaSource(level, probe.atY(y + up))) return y + up - 1;
        }
        return -1;
    }

    /** 5×5 岩浆面积 + 附近实心岩岸，确认这片岩浆是「湖」而不是一条细流或汪洋中心。 */
    private static boolean isLakeSurface(LevelAccessor level, BlockPos surface) {
        int lava = 0;
        for (int ox = -2; ox <= 2; ox++) {
            for (int oz = -2; oz <= 2; oz++) {
                if (isLavaSource(level, surface.offset(ox, 0, oz))) lava++;
            }
        }
        if (lava < LAKE_MIN) return false;

        int shore = 0;
        for (int dy = 0; dy <= 2 && shore < SHORE_MIN; dy++) {
            for (int ox = -4; ox <= 4 && shore < SHORE_MIN; ox++) {
                for (int oz = -4; oz <= 4 && shore < SHORE_MIN; oz++) {
                    if (isSolidRock(level, surface.offset(ox, dy, oz))) shore++;
                }
            }
        }
        return shore >= SHORE_MIN;
    }

    /** 向下找湖底，要求湖底为实心岩石且深度不超过 maxDepth。 */
    private static int findLakeBed(LevelAccessor level, BlockPos surface, int maxDepth) {
        for (int down = 1; down <= maxDepth; down++) {
            BlockPos p = surface.below(down);
            if (isSolidRock(level, p)) return p.getY();
            if (!isLavaSource(level, p)) return -1;
        }
        return -1;
    }

    /** 以湖面一格为起点，在岩浆内随机游走长成 2~5 格不规则矿簇，最高一块露出湖面。 */
    private static boolean growCluster(LevelAccessor level, BlockPos surface, int bedY, RandomSource random) {
        List<BlockPos> cluster = new ArrayList<>();
        cluster.add(surface);
        int target = 2 + random.nextInt(MAX_CLUSTER - 1);

        int guard = 0;
        while (cluster.size() < target && guard++ < 24) {
            BlockPos base = cluster.get(random.nextInt(cluster.size()));
            int dir = random.nextInt(6);
            BlockPos next = switch (dir) {
                case 0 -> base.north();
                case 1 -> base.south();
                case 2 -> base.east();
                case 3 -> base.west();
                case 4 -> base.above();
                default -> base.below();
            };
            if (next.getY() <= bedY || next.getY() > surface.getY()) continue;
            if (Math.abs(next.getX() - surface.getX()) > 3 || Math.abs(next.getZ() - surface.getZ()) > 3) continue;
            if (cluster.contains(next) || !isLavaSource(level, next)) continue;
            cluster.add(next);
        }

        if (cluster.isEmpty()) return false;
        BlockState ore = EndReverie.NETHER_IRON_ORE.get().defaultBlockState();
        for (BlockPos pos : cluster) {
            level.setBlock(pos, ore, 2);
        }
        return true;
    }
}
