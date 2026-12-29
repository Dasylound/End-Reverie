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
     * 完整中国龙形「钻地」枯木巨龙：龙头朝下张开血盆大口，长颈、粗壮四爪龙躯、
     * 渐细长尾与三叉尾鳍一应俱全，总长约 70 格，整体近笔直如巨矛垂直钻入地下。
     */
    private static List<ShapeBlock> buildWoodDragon() {
        List<ShapeBlock> out = new ArrayList<>();
        out.addAll(buildDownwardHead());
        out.addAll(buildVerticalBody());
        return out;
    }

    /** 朝下张口的龙头：y=0 为口沿，向上接龙颈；两颚沿 Z 轴裂开，暗红咽喉与倒挂獠牙。 */
    private static List<ShapeBlock> buildDownwardHead() {
        List<ShapeBlock> out = new ArrayList<>();
        // 两片向前（朝下）略微张开的巨颚
        for (int y = 0; y <= 6; y++) {
            int flare = y < 3 ? 1 : 0;
            for (int z = -4 - flare; z <= -1; z++) {
                for (int x = -3; x <= 3; x++) {
                    if (Math.abs(x) + Math.abs(z) <= 6) {
                        out.add(new ShapeBlock(new BlockPos(x, y, z), ACACIA_LOG));
                    }
                }
            }
            for (int z = 1; z <= 4 + flare; z++) {
                for (int x = -3; x <= 3; x++) {
                    if (Math.abs(x) + Math.abs(z) <= 6) {
                        out.add(new ShapeBlock(new BlockPos(x, y, z), ACACIA_LOG));
                    }
                }
            }
        }
        // 暗红血盆大口 / 咽喉
        for (int y = 1; y <= 7; y++) {
            for (int x = -2; x <= 2; x++) {
                for (int z = -1; z <= 1; z++) {
                    out.add(new ShapeBlock(new BlockPos(x, y, z), EYE));
                }
            }
        }
        // 倒挂獠牙：口沿向下刺出
        for (int z : new int[]{-4, -3, 3, 4}) {
            for (int x : new int[]{-3, -1, 1, 3}) {
                out.add(new ShapeBlock(new BlockPos(x, -1, z), DARK_OAK_LOG));
                out.add(new ShapeBlock(new BlockPos(x, -2, z), DARK_OAK_LOG));
            }
        }
        // 头颅：y=6..13，高额宽颊
        for (int y = 6; y <= 13; y++) {
            int half = y < 10 ? 5 : 4;
            for (int x = -half; x <= half; x++) {
                for (int z = -4; z <= 4; z++) {
                    if ((x + y + z) % 4 == 0) continue; // 镂空减负，外观不变
                    out.add(new ShapeBlock(new BlockPos(x, y, z),
                        (x + y + z) % 3 == 0 ? ACACIA_WOOD : ACACIA_LOG));
                }
            }
        }
        for (int side : new int[]{-1, 1}) {
            // 赤红龙眼，朝外下方俯视猎物
            for (int y = 8; y <= 10; y++) {
                for (int z = -5; z <= -4; z++) {
                    out.add(new ShapeBlock(new BlockPos(side * 5, y, z), EYE));
                }
            }
            // 鹿角状分叉巨角，顺着龙身朝上后方伸展
            for (int k = 1; k <= 9; k++) {
                int x = side * (5 + k / 4);
                int y = 13 + k;
                int z = 1 + k / 3;
                out.add(new ShapeBlock(new BlockPos(x, y, z), DARK_OAK_LOG));
                if (k == 5 || k == 8) {
                    for (int b = 1; b <= 3; b++) {
                        out.add(new ShapeBlock(new BlockPos(x + side * b, y + b, z - 1), DARK_OAK_LOG));
                    }
                }
            }
            // 龙须自口侧向下飘荡
            for (int k = 1; k <= 8; k++) {
                out.add(new ShapeBlock(
                    new BlockPos(side * (4 + k / 3), 5 - k, -3 + k / 3), DARK_OAK_LOG));
            }
        }
        return out;
    }

    /** 空心龙身截面：只铺外壳保持视觉体量，内部镂空大幅降低方块更新量。 */
    private static void addRing(List<ShapeBlock> out, int cx, int y, int cz, int radius, int seed) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > radius * radius + 1) continue;
                if (radius >= 2 && d2 < (radius - 1.5D) * (radius - 1.5D)) continue;
                out.add(new ShapeBlock(new BlockPos(cx + dx, y, cz + dz),
                    (dx + dz + seed) % 5 == 0 ? ACACIA_WOOD : ACACIA_LOG));
            }
        }
    }

    /** 完整龙躯：长颈 y=12..24 → 粗壮四爪龙躯 y=25..44 → 渐细长尾 y=45..66，尾尖至 y=70。 */
    private static List<ShapeBlock> buildVerticalBody() {
        List<ShapeBlock> out = new ArrayList<>();

        // 长颈：半径 2，微 S 摆，带颈脊枯刺
        for (int y = 12; y <= 24; y++) {
            int t = y - 12;
            int cx = (int) Math.round(Math.sin(t * 0.25D) * 1.2D);
            int cz = (int) Math.round(Math.cos(t * 0.20D) * 1.0D);
            addRing(out, cx, y, cz, 2, t);
            if (t % 2 == 0) {
                out.add(new ShapeBlock(new BlockPos(cx, y, cz + 3), DARK_OAK_LOG));
                out.add(new ShapeBlock(new BlockPos(cx, y, cz - 3), DARK_OAK_LOG));
            }
        }

        // 龙躯：半径 4，四面背脊倒刺
        for (int y = 25; y <= 44; y++) {
            int t = y - 25;
            int cx = (int) Math.round(Math.sin(t * 0.18D + 1.0D) * 1.8D);
            int cz = (int) Math.round(Math.cos(t * 0.15D + 0.8D) * 1.5D);
            int radius = t < 16 ? 4 : 3;
            addRing(out, cx, y, cz, radius, t);
            if (t % 2 == 0) {
                out.add(new ShapeBlock(new BlockPos(cx + radius + 1, y, cz), DARK_OAK_LOG));
                out.add(new ShapeBlock(new BlockPos(cx - radius - 1, y, cz), DARK_OAK_LOG));
                out.add(new ShapeBlock(new BlockPos(cx, y, cz + radius + 1), DARK_OAK_LOG));
                out.add(new ShapeBlock(new BlockPos(cx, y, cz - radius - 1), DARK_OAK_LOG));
            }
        }

        // 四只收拢三趾龙爪：前爪 y=30，后爪 y=42
        for (int y : new int[]{30, 42}) {
            int t = y - 25;
            int cx = (int) Math.round(Math.sin(t * 0.18D + 1.0D) * 1.8D);
            int cz = (int) Math.round(Math.cos(t * 0.15D + 0.8D) * 1.5D);
            for (int side : new int[]{-1, 1}) {
                int sx = cx + side * 5;
                for (int k = 0; k <= 4; k++) {
                    out.add(new ShapeBlock(new BlockPos(sx + side * (k == 0 ? 1 : 0), y - k, cz), ACACIA_LOG));
                }
                for (int toe = -1; toe <= 1; toe++) {
                    out.add(new ShapeBlock(new BlockPos(sx + side, y - 5, cz + toe * 2), DARK_OAK_LOG));
                    out.add(new ShapeBlock(new BlockPos(sx + side, y - 6, cz + toe * 2), DARK_OAK_LOG));
                }
            }
        }

        // 渐细长尾：半径 3→2→1→0，一路摆动收束到尾尖，比上一版加长 5 格
        int tailX = 0, tailZ = 0;
        for (int y = 45; y <= 66; y++) {
            int t = y - 45;
            int cx = (int) Math.round(Math.sin(t * 0.22D + 2.6D) * 2.0D);
            int cz = (int) Math.round(Math.cos(t * 0.18D + 2.0D) * 1.6D);
            int radius = t < 4 ? 3 : (t < 9 ? 2 : (t < 15 ? 1 : 0));
            addRing(out, cx, y, cz, radius, t);
            if (t % 3 == 0 && radius >= 2) {
                out.add(new ShapeBlock(new BlockPos(cx, y, cz + radius + 1), DARK_OAK_LOG));
                out.add(new ShapeBlock(new BlockPos(cx, y, cz - radius - 1), DARK_OAK_LOG));
            }
            if (y == 66) { tailX = cx; tailZ = cz; }
        }

        // 尾端三叉枯枝尾鳍，最高到 y=70
        for (int k = 0; k <= 3; k++) {
            int y = 67 + k;
            out.add(new ShapeBlock(new BlockPos(tailX, y, tailZ), DARK_OAK_LOG));
            out.add(new ShapeBlock(new BlockPos(tailX + k / 2, y, tailZ + 1), DARK_OAK_LOG));
            out.add(new ShapeBlock(new BlockPos(tailX - k / 2, y, tailZ - 1), DARK_OAK_LOG));
        }
        return out;
    }
}
