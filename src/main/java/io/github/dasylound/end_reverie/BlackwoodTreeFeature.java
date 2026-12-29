package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * 黑木树：形态随机杂乱——可能很高很粗（2×2 树干）、枝干很多，也可能很矮很稀疏。
 * 只长在末地石与两种绯菌岩上（自然生成于该隐群系时也接受该隐墓土），
 * 长成后把脚下原本的绯菌岩变回末地石；部分枝干尽头会长出黑木鼓包，鼓包周围不生成树叶。
 */
public class BlackwoodTreeFeature extends Feature<NoneFeatureConfiguration> {
    private static final int[][] DIRS = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1},
        {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    public BlackwoodTreeFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        return grow(context.level(), context.origin(), context.random(), true);
    }

    /** 树可扎根的地表：末地石、两种绯菌岩；该隐群系自然生成时也接受该隐墓土。 */
    public static boolean isSoil(BlockState state, boolean allowCainSoil) {
        return state.is(Blocks.END_STONE)
            || state.is(EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get())
            || state.is(EndReverie.THICK_CRIMSON_FUNGUS_STONE_BLOCK.get())
            || (allowCainSoil && state.is(EndReverie.CAIN_SOIL.get()));
    }

    private static boolean isLog(BlockState state) {
        return state.is(EndReverie.BLACKWOOD_LOG_BLOCK.get());
    }

    private static BlockState logState(Direction.Axis axis) {
        return EndReverie.BLACKWOOD_LOG_BLOCK.get().defaultBlockState()
            .setValue(RotatedPillarBlock.AXIS, axis);
    }

    /** 绯菌岩被长成的黑木“消化”回末地石。 */
    private static void revertGround(LevelAccessor level, BlockPos below) {
        if (CrimsonFungusStoneBlock.isFungusGround(level.getBlockState(below))) {
            level.setBlock(below, Blocks.END_STONE.defaultBlockState(), 3);
        }
    }

    private static boolean canGrowThick(LevelAccessor level, BlockPos base, boolean allowCainSoil) {
        for (int ox = 0; ox <= 1; ox++) {
            for (int oz = 0; oz <= 1; oz++) {
                if (!isSoil(level.getBlockState(base.offset(ox, -1, oz)), allowCainSoil)) return false;
                BlockState s = level.getBlockState(base.offset(ox, 0, oz));
                if (ox == 0 && oz == 0) {
                    if (!s.isAir() && !isLog(s)) return false;
                } else if (!s.isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int trunkHeight(LevelAccessor level, BlockPos base, boolean thick) {
        int h = 0;
        for (int dy = 0; dy < 32; dy++) {
            boolean ok = true;
            if (thick) {
                for (int ox = 0; ox <= 1 && ok; ox++) {
                    for (int oz = 0; oz <= 1 && ok; oz++) {
                        BlockState s = level.getBlockState(base.offset(ox, dy, oz));
                        if (dy == 0 && ox == 0 && oz == 0) {
                            if (!s.isAir() && !isLog(s)) ok = false;
                        } else if (!s.isAir()) {
                            ok = false;
                        }
                    }
                }
            } else {
                BlockState s = level.getBlockState(base.above(dy));
                if (dy == 0) {
                    if (!s.isAir() && !isLog(s)) ok = false;
                } else if (!s.isAir()) {
                    ok = false;
                }
            }
            if (!ok) break;
            h++;
        }
        return h;
    }

    /** 从 base 处长出一棵黑木树；base 是树干最底一格（可为空气或作为树苗的黑木）。 */
    public static boolean grow(LevelAccessor level, BlockPos base, RandomSource random, boolean allowCainSoil) {
        BlockState atBase = level.getBlockState(base);
        if (!atBase.isAir() && !isLog(atBase)) return false;
        if (base.getY() < level.getMinY() + 4 || base.getY() > 228) return false;
        if (!isSoil(level.getBlockState(base.below()), allowCainSoil)) return false;

        boolean wantThick = random.nextFloat() < 0.32F && canGrowThick(level, base, allowCainSoil);
        int thickH = wantThick ? trunkHeight(level, base, true) : 0;
        boolean thick = wantThick && thickH >= 5;
        int thinH = thick ? 0 : trunkHeight(level, base, false);
        if (!thick && thinH < 2) return false;

        int height;
        int branches;
        int maxLen;
        if (thick) {
            height = Math.max(5, Math.min(thickH, 10 + random.nextInt(8)));
            branches = 6 + random.nextInt(5);
            maxLen = 5 + random.nextInt(4);
        } else {
            float roll = random.nextFloat();
            if (roll < 0.62F) {
                height = Math.max(2, Math.min(thinH, 7 + random.nextInt(7)));
                branches = 4 + random.nextInt(4);
                maxLen = 4 + random.nextInt(3);
            } else {
                height = Math.max(2, Math.min(thinH, 3 + random.nextInt(4)));
                branches = random.nextInt(3);
                maxLen = 2 + random.nextInt(2);
            }
        }

        // 把树脚下的绯菌岩变回末地石（2×2 粗树干则四格都处理）
        revertGround(level, base.below());
        if (thick) {
            revertGround(level, base.offset(1, -1, 0));
            revertGround(level, base.offset(0, -1, 1));
            revertGround(level, base.offset(1, -1, 1));
        }

        // 树干
        for (int dy = 0; dy < height; dy++) {
            if (thick) {
                for (int ox = 0; ox <= 1; ox++) {
                    for (int oz = 0; oz <= 1; oz++) {
                        level.setBlock(base.offset(ox, dy, oz), logState(Direction.Axis.Y), 3);
                    }
                }
            } else {
                level.setBlock(base.above(dy), logState(Direction.Axis.Y), 3);
            }
        }

        List<BlockPos> burls = new ArrayList<>();
        List<BlockPos> leafSpots = new ArrayList<>();
        List<Integer> leafRadii = new ArrayList<>();

        // 枝干：从树干不同高度向外斜/横伸出，可能上下起伏
        int bottomY = base.getY();
        for (int b = 0; b < branches; b++) {
            int dy = 1 + random.nextInt(Math.max(1, height - 1));
            int[] d = DIRS[random.nextInt(DIRS.length)];
            int dx = d[0];
            int dz = d[1];
            int sx = (thick && dx > 0) ? 1 : 0;
            int sz = (thick && dz > 0) ? 1 : 0;
            int len = 2 + random.nextInt(maxLen + 1);
            BlockPos end = base.offset(sx, dy, sz);
            int moved = 0;
            int curY = end.getY();
            int lastDx = dx;
            int lastDz = dz;
            for (int step = 0; step < len; step++) {
                int stepDx = 0;
                int stepDz = 0;
                if (dx != 0 && dz != 0) {
                    if ((step & 1) == 0) stepDx = dx;
                    else stepDz = dz;
                } else {
                    stepDx = dx;
                    stepDz = dz;
                }
                int stepDy = 0;
                if (random.nextFloat() < 0.22F) {
                    if (curY <= bottomY + 1) stepDy = 1;
                    else if (curY >= bottomY + height + 2) stepDy = -1;
                    else stepDy = random.nextBoolean() ? 1 : -1;
                }
                BlockPos next = end.offset(stepDx, stepDy, stepDz);
                if (next.getY() <= bottomY + 1) {
                    next = end.offset(stepDx, 1, stepDz);
                }
                BlockState ns = level.getBlockState(next);
                if (ns.isAir()) {
                    Direction.Axis axis = stepDx != 0 ? Direction.Axis.X
                        : (stepDz != 0 ? Direction.Axis.Z : Direction.Axis.Y);
                    level.setBlock(next, logState(axis), 3);
                    end = next;
                    curY = next.getY();
                    lastDx = stepDx;
                    lastDz = stepDz;
                    moved++;
                } else if (isLog(ns)) {
                    end = next;
                    curY = next.getY();
                    lastDx = stepDx;
                    lastDz = stepDz;
                } else {
                    break;
                }
            }
            if (moved == 0) continue;

            // 枝干尽头概率长鼓包；长鼓包的枝头不铺树叶
            boolean burl = random.nextFloat() < (thick ? 0.42F : 0.30F);
            if (burl) {
                BlockPos burlPos = end.offset(lastDx, 0, lastDz);
                if (level.getBlockState(burlPos).isAir()) {
                    level.setBlock(burlPos, EndReverie.BLACKWOOD_BURL_BLOCK.get().defaultBlockState(), 3);
                    burls.add(burlPos);
                    continue;
                }
            }
            leafSpots.add(end);
            leafRadii.add(thick ? 1 + random.nextInt(2) : (random.nextFloat() < 0.25F ? 2 : 1));
        }

        // 树冠
        int crownRx = thick ? 3 : (height >= 6 ? 2 + random.nextInt(2) : 1 + random.nextInt(2));
        leafSpots.add(base.above(height - 1));
        leafRadii.add(Math.max(1, crownRx - 1));
        leafSpots.add(base.above(height));
        leafRadii.add(crownRx);
        if (thick) {
            leafSpots.add(base.offset(1, height, 1));
            leafRadii.add(crownRx);
        }

        for (int i = 0; i < leafSpots.size(); i++) {
            int r = leafRadii.get(i);
            leafBlob(level, leafSpots.get(i), r, r >= 3 ? 2 : 1, random, burls);
        }
        return true;
    }

    private static void leafBlob(LevelAccessor level, BlockPos center, int rx, int ry,
                                 RandomSource random, List<BlockPos> burls) {
        for (int dx = -rx; dx <= rx; dx++) {
            for (int dz = -rx; dz <= rx; dz++) {
                for (int dy = -ry; dy <= ry; dy++) {
                    double norm = (dx * dx + dz * dz) / (double) (rx * rx)
                        + (dy * dy) / (double) (ry * ry);
                    if (norm > 1.0D + (random.nextFloat() - 0.5D) * 0.4D) continue;
                    if (random.nextFloat() < 0.16F) continue;
                    BlockPos p = center.offset(dx, dy, dz);
                    if (!level.getBlockState(p).isAir()) continue;
                    if (nearBurl(p, burls)) continue;
                    level.setBlock(p, EndReverie.BLACKWOOD_LEAVES_BLOCK.get().defaultBlockState(), 3);
                }
            }
        }
    }

    /** 鼓包 3×3×3 邻域内不铺树叶，保证鼓包不被树叶包裹。 */
    private static boolean nearBurl(BlockPos p, List<BlockPos> burls) {
        for (BlockPos b : burls) {
            if (Math.abs(p.getX() - b.getX()) <= 1
                && Math.abs(p.getY() - b.getY()) <= 1
                && Math.abs(p.getZ() - b.getZ()) <= 1) {
                return true;
            }
        }
        return false;
    }
}
