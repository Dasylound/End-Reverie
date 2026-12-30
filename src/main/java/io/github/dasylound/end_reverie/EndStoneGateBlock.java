package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 末地石大门：单扇高 3、宽 2、厚 0.5，绕门轴（锚点格边缘的一条竖轴）每次右键旋转 45 度。
 * 像活塞一样：占位格跟着旋转后的门板搬到新位置，挡住去路的实体会被挤开，只有不可替换的方块才会阻挡旋转。
 * 占位方块本身不渲染网格模型，门板由锚点格的方块实体渲染器按 ANGLE 绘制；每格碰撞箱按当前位置实时裁剪。
 */
public class EndStoneGateBlock extends Block implements EntityBlock {
    public static final MapCodec<EndStoneGateBlock> CODEC = simpleCodec(EndStoneGateBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 0..7 对应 0..315 度，每次右键 +45 度。 */
    public static final IntegerProperty ANGLE = IntegerProperty.create("angle", 0, 7);
    /** 编码：row(0..2) * 25 + (dz+2) * 5 + (dx+2)，dx/dz 是相对锚点格（门轴所在格）的水平偏移，范围 -2..2。 */
    public static final IntegerProperty SLOT = IntegerProperty.create("slot", 0, 74);
    /** 门轴锚点格（相对偏移 0,0，第一行）的 SLOT 值，渲染器只在该格绘制整扇门。 */
    public static final int ANCHOR_SLOT = encodeSlot(0, 0, 0);

    private static final boolean[] REMOVING = new boolean[1];
    private static final VoxelShape[][][] SHAPES = new VoxelShape[6][8][75];
    /** 每个朝向/角度的水平占位掩码：bit = (dz+2)*5 + (dx+2)（0..24）。 */
    private static final int[][] OCCUPIED = new int[6][8];

    public EndStoneGateBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
            .setValue(FACING, Direction.NORTH).setValue(ANGLE, 0).setValue(SLOT, ANCHOR_SLOT));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ANGLE, SLOT);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state.getValue(FACING), state.getValue(ANGLE), state.getValue(SLOT));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EndStoneGateBlockEntity(pos, state);
    }

    // ==================== 坐标与朝向 ====================

    /** 门板初始展开方向（局部 +X）。 */
    public static Direction widthDirection(Direction facing) {
        return facing.getClockWise();
    }

    /** 展开方向对应的 Y 轴旋转角（度），让模型局部 +X 对齐 widthDirection。 */
    public static float facingYaw(Direction facing) {
        return switch (widthDirection(facing)) {
            case EAST -> 0.0F;
            case SOUTH -> -90.0F;
            case WEST -> 180.0F;
            default -> 90.0F; // NORTH
        };
    }

    /** 门轴在锚点格内的局部 X 坐标。 */
    public static float hingeX(Direction facing) {
        return 0.5F - 0.5F * widthDirection(facing).getStepX();
    }

    /** 门轴在锚点格内的局部 Z 坐标。 */
    public static float hingeZ(Direction facing) {
        return 0.5F - 0.5F * widthDirection(facing).getStepZ();
    }

    public static int encodeSlot(int row, int dx, int dz) {
        return row * 25 + (dz + 2) * 5 + (dx + 2);
    }

    public static int slotRow(int slot) { return Math.floorDiv(slot, 25); }
    public static int slotDx(int slot) { return slot % 5 - 2; }
    public static int slotDz(int slot) { return (slot % 25) / 5 - 2; }

    /** 由任意一格反推门轴锚点格。 */
    public static BlockPos anchorOf(BlockPos pos, BlockState state) {
        int slot = state.getValue(SLOT);
        return pos.offset(-slotDx(slot), -slotRow(slot), -slotDz(slot));
    }

    /** 该朝向/角度下门板（含门轴锚点格）覆盖的水平偏移掩码。 */
    public static int occupiedMask(Direction facing, int angle) {
        int fi = facing.ordinal();
        int cached = OCCUPIED[fi][angle];
        if (cached != 0) return cached;
        double hx = hingeX(facing);
        double hz = hingeZ(facing);
        double rad = Math.toRadians(facingYaw(facing) + angle * 45.0F);
        double dx = Math.cos(rad);
        double dz = -Math.sin(rad);
        double tx = Math.sin(rad);
        double tz = Math.cos(rad);
        int mask = 0;
        final int res = 16;
        final double step = 1.0D / res;
        for (int oz = -2; oz <= 2; oz++) {
            for (int ox = -2; ox <= 2; ox++) {
                boolean hit = false;
                for (int sx = 0; sx < res && !hit; sx++) {
                    for (int sz = 0; sz < res && !hit; sz++) {
                        double px = ox + (sx + 0.5D) * step - hx;
                        double pz = oz + (sz + 0.5D) * step - hz;
                        double along = px * dx + pz * dz;
                        double thick = px * tx + pz * tz;
                        if (along >= 0.0D && along <= 2.0D && thick >= 0.0D && thick <= 0.5D) hit = true;
                    }
                }
                if (hit) mask |= 1 << ((oz + 2) * 5 + (ox + 2));
            }
        }
        // 锚点格始终占位，保证门轴这一格不会变成空气、渲染器也有落脚点
        mask |= 1 << ((0 + 2) * 5 + (0 + 2));
        OCCUPIED[fi][angle] = mask;
        return mask;
    }

    /** 整扇门占用的全部方块格（3 行 × 水平掩码）。 */
    public static List<BlockPos> occupiedPositions(BlockPos anchor, Direction facing, int angle) {
        int mask = occupiedMask(facing, angle);
        List<BlockPos> out = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int idx = 0; idx < 25; idx++) {
                if ((mask & (1 << idx)) == 0) continue;
                out.add(anchor.offset(idx % 5 - 2, row, idx / 5 - 2));
            }
        }
        return out;
    }

    /** 按门角度把门板（长 2、高 3、厚 0.5，贴在门轴后侧）裁到本格内，得到本格碰撞箱。 */
    private static VoxelShape shapeFor(Direction facing, int angle, int slot) {
        int fi = facing.ordinal();
        VoxelShape cached = SHAPES[fi][angle][slot];
        if (cached != null) return cached;
        int dx = slotDx(slot);
        int dz = slotDz(slot);
        double hx = hingeX(facing);
        double hz = hingeZ(facing);
        double rad = Math.toRadians(facingYaw(facing) + angle * 45.0F);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        final int res = 16;
        final double step = 1.0D / res;
        List<AABB> boxes = new ArrayList<>();
        for (int sx = 0; sx < res; sx++) {
            for (int sz = 0; sz < res; sz++) {
                double px = dx + (sx + 0.5D) * step - hx;
                double pz = dz + (sz + 0.5D) * step - hz;
                double along = px * cos - pz * sin;
                double thick = px * sin + pz * cos;
                if (along >= 0.0D && along <= 2.0D && thick >= 0.0D && thick <= 0.5D) {
                    boxes.add(new AABB(sx * step, 0.0D, sz * step,
                        (sx + 1) * step, 1.0D, (sz + 1) * step));
                }
            }
        }
        if (boxes.isEmpty()) {
            cached = Shapes.empty();
        } else if (boxes.size() == res * res) {
            cached = Shapes.block();
        } else {
            VoxelShape shape = Shapes.empty();
            for (AABB box : boxes) shape = Shapes.or(shape, Shapes.create(box));
            cached = shape.optimize();
        }
        SHAPES[fi][angle][slot] = cached;
        return cached;
    }

    // ==================== 放置与旋转 ====================

    /** 在给定锚点按初始角度（0 度）放好整扇门，返回门轴锚点格。 */
    public static void placeGate(Level level, BlockPos anchor, Direction facing) {
        Block base = EndReverie.END_STONE_GATE_BLOCK.get();
        for (BlockPos p : occupiedPositions(anchor, facing, 0)) {
            int row = p.getY() - anchor.getY();
            int dx = p.getX() - anchor.getX();
            int dz = p.getZ() - anchor.getZ();
            level.setBlock(p, base.defaultBlockState()
                .setValue(FACING, facing).setValue(ANGLE, 0)
                .setValue(SLOT, encodeSlot(row, dx, dz)), 3);
        }
    }

    /**
     * 右键把整扇门绕门轴 +45 度：占位格像活塞一样搬到新角度门板覆盖的格子。
     * 新格子有其它方块（不可替换）才阻挡；挡在门板位置的实体会被挤开。
     */
    public static boolean rotateGate(Level level, BlockPos clicked, BlockState state, Player actor) {
        if (!(state.getBlock() instanceof EndStoneGateBlock)) return false;
        BlockPos anchor = anchorOf(clicked, state);
        BlockState anchorState = level.getBlockState(anchor);
        if (!(anchorState.getBlock() instanceof EndStoneGateBlock)) return false;
        if (!anchorOf(anchor, anchorState).equals(anchor)) return false;
        Direction facing = anchorState.getValue(FACING);
        int oldAngle = anchorState.getValue(ANGLE);
        int next = (oldAngle + 1) % 8;

        List<BlockPos> oldPositions = occupiedPositions(anchor, facing, oldAngle);
        List<BlockPos> newPositions = occupiedPositions(anchor, facing, next);
        Set<BlockPos> newSet = new HashSet<>(newPositions);

        // 方块阻挡检查：新位置只能是本门占位、空气或可替换方块（草、流体等）
        for (BlockPos p : newPositions) {
            BlockState bs = level.getBlockState(p);
            if (bs.getBlock() instanceof EndStoneGateBlock) {
                if (!anchorOf(p, bs).equals(anchor)) return false;
            } else if (!bs.isAir() && !bs.canBeReplaced()) {
                return false;
            }
        }

        // 先把新门板位置上的实体挤开（活塞式）
        pushEntities(level, anchor, facing, next);

        // 移除不再需要的旧占位格
        for (BlockPos p : oldPositions) {
            if (newSet.contains(p)) continue;
            BlockState bs = level.getBlockState(p);
            if (bs.getBlock() instanceof EndStoneGateBlock && anchorOf(p, bs).equals(anchor)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        // 写入新占位格
        Block base = EndReverie.END_STONE_GATE_BLOCK.get();
        for (BlockPos p : newPositions) {
            int row = p.getY() - anchor.getY();
            int dx = p.getX() - anchor.getX();
            int dz = p.getZ() - anchor.getZ();
            level.setBlock(p, base.defaultBlockState()
                .setValue(FACING, facing).setValue(ANGLE, next)
                .setValue(SLOT, encodeSlot(row, dx, dz)), 3);
        }
        level.playSound(null, anchor, SoundType.STONE.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.0F);
        return true;
    }

    /** 把与旋转后门板（2 长 × 3 高 × 0.5 厚）重叠的实体沿门板局部坐标最近的方向推出去。 */
    private static void pushEntities(Level level, BlockPos anchor, Direction facing, int angle) {
        double rad = Math.toRadians(facingYaw(facing) + angle * 45.0F);
        double ax = Math.cos(rad);
        double az = -Math.sin(rad);
        double tx = Math.sin(rad);
        double tz = Math.cos(rad);
        double hx = anchor.getX() + hingeX(facing);
        double hz = anchor.getZ() + hingeZ(facing);
        AABB search = new AABB(hx - 3.5D, anchor.getY() - 0.5D, hz - 3.5D,
            hx + 3.5D, anchor.getY() + 3.5D, hz + 3.5D);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, search,
                e -> e.isAlive() && !e.isSpectator())) {
            AABB box = entity.getBoundingBox();
            if (box.maxY <= anchor.getY() || box.minY >= anchor.getY() + 3.0D) continue;
            double alongMin = Double.MAX_VALUE, alongMax = -Double.MAX_VALUE;
            double thickMin = Double.MAX_VALUE, thickMax = -Double.MAX_VALUE;
            for (int cx = 0; cx < 2; cx++) {
                double x = (cx == 0 ? box.minX : box.maxX) - hx;
                for (int cz = 0; cz < 2; cz++) {
                    double z = (cz == 0 ? box.minZ : box.maxZ) - hz;
                    double along = x * ax + z * az;
                    double thick = x * tx + z * tz;
                    if (along < alongMin) alongMin = along;
                    if (along > alongMax) alongMax = along;
                    if (thick < thickMin) thickMin = thick;
                    if (thick > thickMax) thickMax = thick;
                }
            }
            if (alongMax <= 0.0D || alongMin >= 2.0D || thickMax <= 0.0D || thickMin >= 0.5D) continue;
            double eps = 0.01D;
            double pushAlongNeg = -(alongMax + eps);
            double pushAlongPos = 2.0D - alongMin + eps;
            double pushThickNeg = -(thickMax + eps);
            double pushThickPos = 0.5D - thickMin + eps;
            double shiftAlong = 0.0D, shiftThick = 0.0D;
            double best = Math.abs(pushThickNeg);
            shiftThick = pushThickNeg;
            if (Math.abs(pushThickPos) < best) { best = Math.abs(pushThickPos); shiftAlong = 0; shiftThick = pushThickPos; }
            if (Math.abs(pushAlongNeg) < best) { best = Math.abs(pushAlongNeg); shiftAlong = pushAlongNeg; shiftThick = 0; }
            if (Math.abs(pushAlongPos) < best) { best = Math.abs(pushAlongPos); shiftAlong = pushAlongPos; shiftThick = 0; }
            Vec3 delta = new Vec3(ax * shiftAlong + tx * shiftThick, 0.0D, az * shiftAlong + tz * shiftThick);
            entity.move(MoverType.PISTON, delta);
        }
    }

    /** 玩家破坏任意一格时连带移除整扇门；掉落由战利品表按精准采集判定。 */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        BlockPos anchor = anchorOf(pos, state);
        BlockState anchorState = level.getBlockState(anchor);
        if (!(anchorState.getBlock() instanceof EndStoneGateBlock)) return state;
        if (!REMOVING[0]) {
            REMOVING[0] = true;
            try {
                for (BlockPos p : occupiedPositions(anchor, anchorState.getValue(FACING), anchorState.getValue(ANGLE))) {
                    if (!p.equals(pos) && level.getBlockState(p).getBlock() instanceof EndStoneGateBlock) {
                        level.removeBlock(p, false);
                    }
                }
            } finally {
                REMOVING[0] = false;
            }
        }
        return state;
    }
}
