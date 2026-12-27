package io.github.dasylound.end_reverie;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 葬枯枝爪的实体方块木构：枯树是真实的巨型金合欢原木树（不带树叶），
 * 木龙是金合欢原木与暗红龙眼拼成的巨龙形体，全部由服务端放置、客户端正常同步，
 * 彻底杜绝贴图/透明裁切导致的「看不见特效」。
 */
public final class WitheredWoodBuilder {

    public record ShapeBlock(BlockPos offset, BlockState state) {}

    private static final BlockState ACACIA_LOG = Blocks.ACACIA_LOG.defaultBlockState();
    private static final BlockState ACACIA_WOOD = Blocks.ACACIA_WOOD.defaultBlockState();
    private static final BlockState DARK_OAK_LOG = Blocks.DARK_OAK_LOG.defaultBlockState();
    private static final BlockState EYE = Blocks.NETHER_WART_BLOCK.defaultBlockState();

    private static final List<ShapeBlock> TREE_SHAPE = buildAcaciaTree();
    private static final List<ShapeBlock> DRAGON_SHAPE = buildWoodDragon();

    private WitheredWoodBuilder() {}

    public static List<ShapeBlock> shape(byte kind) {
        return kind == WitheredEffectEntity.KIND_DRAGON ? DRAGON_SHAPE : TREE_SHAPE;
    }

    /** 仅放置于空气方块，返回实际放置的形体条目，供消散时精确回收。 */
    public static List<ShapeBlock> place(ServerLevel level, BlockPos origin, List<ShapeBlock> shape) {
        List<ShapeBlock> placed = new ArrayList<>(shape.size());
        for (ShapeBlock b : shape) {
            BlockPos pos = origin.offset(b.offset());
            if (level.getBlockState(pos).isAir()) {
                level.setBlock(pos, b.state(), Block.UPDATE_CLIENTS);
                placed.add(b);
            }
        }
        return placed;
    }

    /** 带原点的精确回收：只回收自己放置且方块类型仍匹配的坐标，绝不误删玩家建筑或地形。 */
    public static void clear(ServerLevel level, BlockPos origin, List<ShapeBlock> placed) {
        for (ShapeBlock b : placed) {
            BlockPos pos = origin.offset(b.offset());
            if (level.getBlockState(pos).getBlock() == b.state().getBlock()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** 巨型金合欢原木树：5×5 根盘、3×3 粗干、伞状张开粗枝，全部原木、零树叶。 */
    private static List<ShapeBlock> buildAcaciaTree() {
        List<ShapeBlock> out = new ArrayList<>();
        Random rnd = new Random(20261228L);

        // 根盘：半径 3 的厚实原木基座，牢牢扎进地面
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                if (x * x + z * z <= 10) {
                    out.add(new ShapeBlock(new BlockPos(x, 0, z), ACACIA_WOOD));
                    if (x * x + z * z <= 5) {
                        out.add(new ShapeBlock(new BlockPos(x, 1, z), ACACIA_WOOD));
                    }
                }
            }
        }

        // 主干：3×3 粗干直冲 16 格，再收成十字与独顶，整体高约 22 格
        for (int y = 0; y <= 16; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    out.add(new ShapeBlock(new BlockPos(x, y, z), ACACIA_LOG));
                }
            }
        }
        for (int y = 17; y <= 20; y++) {
            out.add(new ShapeBlock(new BlockPos(0, y, 0), ACACIA_LOG));
            out.add(new ShapeBlock(new BlockPos(1, y, 0), ACACIA_LOG));
            out.add(new ShapeBlock(new BlockPos(-1, y, 0), ACACIA_LOG));
            out.add(new ShapeBlock(new BlockPos(0, y, 1), ACACIA_LOG));
            out.add(new ShapeBlock(new BlockPos(0, y, -1), ACACIA_LOG));
        }
        out.add(new ShapeBlock(new BlockPos(0, 21, 0), ACACIA_LOG));
        out.add(new ShapeBlock(new BlockPos(0, 22, 0), DARK_OAK_LOG));

        // 八条金合欢式张开粗枝：斜向上外扩 10~13 格，末端再分两叉，撑起 24 格宽的枯木树冠骨架
        int branches = 8;
        for (int b = 0; b < branches; b++) {
            double angle = (b / (double) branches) * Math.PI * 2.0D + 0.24D;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            int baseY = 9 + (b % 3) * 2;
            int len = 10 + rnd.nextInt(4);
            double px = 0.0D, pz = 0.0D;
            double py = baseY;
            for (int step = 1; step <= len; step++) {
                px += dx * 1.05D;
                pz += dz * 1.05D;
                py += 0.42D;
                int bx = (int) Math.round(px);
                int bz = (int) Math.round(pz);
                int by = (int) Math.round(py);
                out.add(new ShapeBlock(new BlockPos(bx, by, bz), ACACIA_LOG));
                if (step <= 5) {
                    out.add(new ShapeBlock(new BlockPos(bx + 1, by, bz), ACACIA_LOG));
                    out.add(new ShapeBlock(new BlockPos(bx, by, bz + 1), ACACIA_LOG));
                }
                if (step == len - 2) {
                    // 末端双叉，金合欢典型平顶枯枝
                    for (int s = -1; s <= 1; s += 2) {
                        double subAngle = angle + s * 0.55D;
                        double cx = bx, cz = bz, cy = by;
                        for (int k = 1; k <= 4; k++) {
                            cx += Math.cos(subAngle) * 1.0D;
                            cz += Math.sin(subAngle) * 1.0D;
                            cy += 0.35D;
                            out.add(new ShapeBlock(
                                new BlockPos((int) Math.round(cx), (int) Math.round(cy), (int) Math.round(cz)),
                                DARK_OAK_LOG));
                        }
                    }
                }
            }
        }
        return out;
    }

    /**
     * 中国龙形枯木巨龙：无翼，蜿蜒 S 形长躯（约 50 格）、长吻鹿角与龙须、
     * 赤红龙眼、背脊枯刺与四只三趾龙爪，全部由金合欢原木等不透明方块搭成。
     */
    private static List<ShapeBlock> buildWoodDragon() {
        List<ShapeBlock> out = new ArrayList<>();

        // 龙头：长吻朝 -Z 俯冲方向，高额头 + 赤红龙眼
        for (int z = -15; z <= -10; z++) {
            int halfW = z < -13 ? 2 : 3;
            for (int x = -halfW; x <= halfW; x++) {
                for (int y = 2; y <= 5; y++) {
                    out.add(new ShapeBlock(new BlockPos(x, y, z), ACACIA_LOG));
                }
            }
            for (int x = -halfW + 1; x <= halfW - 1; x++) {
                out.add(new ShapeBlock(new BlockPos(x, 1, z), DARK_OAK_LOG));
            }
        }
        for (int z = -10; z <= -5; z++) {
            for (int x = -5; x <= 5; x++) {
                for (int y = 1; y <= 7; y++) {
                    out.add(new ShapeBlock(new BlockPos(x, y, z),
                        (x + y + z) % 4 == 0 ? ACACIA_WOOD : ACACIA_LOG));
                }
            }
        }
        for (int side : new int[]{-1, 1}) {
            // 赤红龙眼
            for (int x = side * 5; side * x <= 5; x += side) {
                for (int y = 5; y <= 6; y++) {
                    for (int z = -11; z <= -10; z++) {
                        out.add(new ShapeBlock(new BlockPos(x, y, z), EYE));
                    }
                }
            }
            // 鹿角状分叉巨角，向后上方伸展
            for (int k = 1; k <= 11; k++) {
                int x = side * (5 + k / 3);
                int y = 7 + k;
                int z = -7 + k / 2;
                out.add(new ShapeBlock(new BlockPos(x, y, z), DARK_OAK_LOG));
                if (k == 6 || k == 9) {
                    for (int b = 1; b <= 4; b++) {
                        out.add(new ShapeBlock(
                            new BlockPos(x + side * b, y + b / 2, z - b), DARK_OAK_LOG));
                    }
                }
            }
            // 飘逸龙须：自吻侧向外后方延伸
            for (int k = 1; k <= 9; k++) {
                out.add(new ShapeBlock(
                    new BlockPos(side * (3 + k / 2), 3 + k / 4, -13 + k), DARK_OAK_LOG));
            }
        }

        // 蜿蜒 S 形长躯 + 背脊枯刺：t=0..46，龙头后方一路盘绕至尾尖
        for (int t = 0; t <= 46; t++) {
            int z = -5 + t;
            int cx = (int) Math.round(Math.sin(t * 0.21D) * 5.5D);
            int cy = 4 + (int) Math.round(Math.sin(t * 0.15D) * 2.0D) + t / 10;
            int radius = t < 8 ? 4 : (t < 26 ? 3 : (t < 38 ? 2 : 1));
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    if (dx * dx + dy * dy > radius * radius + 1) continue;
                    out.add(new ShapeBlock(new BlockPos(cx + dx, cy + dy, z),
                        (dx + dy + t) % 5 == 0 ? ACACIA_WOOD : ACACIA_LOG));
                }
            }
            if (t % 2 == 0 && radius >= 2) {
                for (int s = 1; s <= 2; s++) {
                    out.add(new ShapeBlock(new BlockPos(cx, cy + radius + s, z), DARK_OAK_LOG));
                }
            }
        }

        // 四只三趾龙爪：前爪 t=11、后爪 t=29，各向左右伸出
        for (int t : new int[]{11, 29}) {
            int z = -5 + t;
            int cx = (int) Math.round(Math.sin(t * 0.21D) * 5.5D);
            int cy = 4 + (int) Math.round(Math.sin(t * 0.15D) * 2.0D) + t / 10;
            int radius = t < 26 ? 3 : 2;
            for (int side : new int[]{-1, 1}) {
                for (int k = 1; k <= 5; k++) {
                    int x = cx + side * (radius + k);
                    int y = cy - k / 2;
                    out.add(new ShapeBlock(new BlockPos(x, y, z), ACACIA_LOG));
                    if (k >= 3) {
                        // 三趾利爪
                        for (int toe = -1; toe <= 1; toe++) {
                            out.add(new ShapeBlock(new BlockPos(x + side, y - 1, z + toe * 2), DARK_OAK_LOG));
                            out.add(new ShapeBlock(new BlockPos(x + side * 2, y - 2, z + toe * 3), DARK_OAK_LOG));
                        }
                    }
                }
            }
        }

        // 尾端枯枝尾鳍
        int tailX = (int) Math.round(Math.sin(46 * 0.21D) * 5.5D);
        int tailY = 4 + (int) Math.round(Math.sin(46 * 0.15D) * 2.0D) + 46 / 10;
        for (int k = 1; k <= 6; k++) {
            out.add(new ShapeBlock(new BlockPos(tailX + k / 3, tailY + k / 2, 41 + k), DARK_OAK_LOG));
            out.add(new ShapeBlock(new BlockPos(tailX - k / 3, tailY + k / 2, 41 + k), DARK_OAK_LOG));
        }
        return out;
    }
}
