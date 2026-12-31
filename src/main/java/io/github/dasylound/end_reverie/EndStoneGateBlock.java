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
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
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
 * HINGE 决定门轴在哪一侧（同原版门）：LEFT 门与相邻的 RIGHT 门会自动配对，一起对开。
 */
public class EndStoneGateBlock extends Block implements EntityBlock {
    public static final MapCodec<EndStoneGateBlock> CODEC = simpleCodec(EndStoneGateBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 门轴侧：RIGHT 沿 facing 顺时针展开（原行为），LEFT 镜像。 */
    public static final EnumProperty<DoorHingeSide> HINGE = BlockStateProperties.DOOR_HINGE;
    /** 0..7 对应 0..315 度，每次右键 +45 度。 */
    public static final IntegerProperty ANGLE = IntegerProperty.create("angle", 0, 7);
    /** 编码：row(0..2) * 25 + (dz+2) * 5 + (dx+2)，dx/dz 是相对锚点格（门轴所在格）的水平偏移，范围 -2..2。 */
    public static final IntegerProperty SLOT = IntegerProperty.create("slot", 0, 74);
    /** 门轴锚点格（相对偏移 0,0，第一行）的 SLOT 值，渲染器只在该格绘制整扇门。 */
    public static final int ANCHOR_SLOT = encodeSlot(0, 0, 0);

    private static final boolean[] REMOVING = new boolean[1];
    private static final VoxelShape[][][][] SHAPES = new VoxelShape[6][2][8][75];
    /** 每个朝向/铰链/角度的水平占位掩码：bit = (dz+2)*5 + (dx+2)（0..24）。 */
    private static final int[][][] OCCUPIED = new int[6][2][8];

    public EndStoneGateBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
            .setValue(FACING, Direction.NORTH).setValue(HINGE, DoorHingeSide.RIGHT)
            .setValue(ANGLE, 0).setValue(SLOT, ANCHOR_SLOT));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HINGE, ANGLE, SLOT);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state.getValue(FACING), state.getValue(HINGE), state.getValue(ANGLE), state.getValue(SLOT));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EndStoneGateBlockEntity(pos, state);
    }

    // ==================== 坐标与朝向 ====================

    /** 门板初始展开方向（局部 +X）。 */
    public static Direction widthDirection(Direction facing, DoorHingeSide hinge) {
        return hinge == DoorHingeSide.LEFT ? facing.getCounterClockWise() : facing.getClockWise();
    }

    /** 展开方向对应的 Y 轴旋转角（度），让模型局部 +X 对齐 widthDirection。 */
    public static float facingYaw(Direction facing, DoorHingeSide hinge) {
        return switch (widthDirection(facing, hinge)) {
            case EAST -> 0.0F;
            case SOUTH -> -90.0F;
            case WEST -> 180.0F;
            default -> 90.0F; // NORTH
        };
    }

    /** 当前角度对应的 Y 轴旋转角（度）；LEFT 铰链为镜像旋转，保证成对门对称开合。 */
    public static float rotationDegrees(Direction facing, DoorHingeSide hinge, int angle) {
        float yaw = facingYaw(facing, hinge);
        return hinge == DoorHingeSide.LEFT ? yaw - angle * 45.0F : yaw + angle * 45.0F;
    }

    /** 门轴在锚点格内的局部 X 坐标（位于格子的外侧面一条竖边，转动时不会扫进相邻墙体）。 */
    public static float hingeX(Direction facing, DoorHingeSide hinge) {
        return 0.5F - 0.5F * widthDirection(facing, hinge).getStepX() + 0.5F * facing.getStepX();
    }

    /** 门轴在锚点格内的局部 Z 坐标。 */
    public static float hingeZ(Direction facing, DoorHingeSide hinge) {
        return 0.5F - 0.5F * widthDirection(facing, hinge).getStepZ() + 0.5F * facing.getStepZ();
    }

    /** 门板厚度方向的范围（相对门轴的局部 Z）：LEFT 在门轴内侧负方向，RIGHT 在正方向，两者关闭时都贴墙外侧。 */
    public static float thickMin(DoorHingeSide hinge) { return hinge == DoorHingeSide.LEFT ? -0.5F : 0.0F; }
    public static float thickMax(DoorHingeSide hinge) { return hinge == DoorHingeSide.LEFT ? 0.0F : 0.5F; }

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

    /** 该朝向/铰链/角度下门板（含门轴锚点格）覆盖的水平偏移掩码。 */
    public static int occupiedMask(Direction facing, DoorHingeSide hinge, int angle) {
        int fi = facing.ordinal();
        int hi = hinge.ordinal();
        int cached = OCCUPIED[fi][hi][angle];
        if (cached != 0) return cached;
        double hx = hingeX(facing, hinge);
        double hz = hingeZ(facing, hinge);
        double rad = Math.toRadians(rotationDegrees(facing, hinge, angle));
        double dx = Math.cos(rad);
        double dz = -Math.sin(rad);
        double tx = Math.sin(rad);
        double tz = Math.cos(rad);
        int mask = 0;
        final double tMin = thickMin(hinge);
        final double tMax = thickMax(hinge);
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
                        if (along >= 0.0D && along <= 2.0D && thick >= tMin && thick <= tMax) hit = true;
                    }
                }
                if (hit) mask |= 1 << ((oz + 2) * 5 + (ox + 2));
            }
        }
        // 锚点格始终占位，保证门轴这一格不会变成空气、渲染器也有落脚点
        mask |= 1 << ((0 + 2) * 5 + (0 + 2));
        OCCUPIED[fi][hi][angle] = mask;
        return mask;
    }

    /** 整扇门占用的全部方块格（3 行 × 水平掩码）。 */
    public static List<BlockPos> occupiedPositions(BlockPos anchor, Direction facing, DoorHingeSide hinge, int angle) {
        int mask = occupiedMask(facing, hinge, angle);
        List<BlockPos> out = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int idx = 0; idx < 25; idx++) {
                if ((mask & (1 << idx)) == 0) continue;
                out.add(anchor.offset(idx % 5 - 2, row, idx / 5 - 2));
            }
        }
        return out;
    }

    public static List<BlockPos> occupiedPositions(BlockPos anchor, Direction facing, int angle) {
        return occupiedPositions(anchor, facing, DoorHingeSide.RIGHT, angle);
    }

    /** 按门角度把门板（长 2、高 3、厚 0.5，贴在门轴后侧）裁到本格内，得到本格碰撞箱。 */
    private static VoxelShape shapeFor(Direction facing, DoorHingeSide hinge, int angle, int slot) {
        int fi = facing.ordinal();
        int hi = hinge.ordinal();
        VoxelShape cached = SHAPES[fi][hi][angle][slot];
        if (cached != null) return cached;
        int dx = slotDx(slot);
        int dz = slotDz(slot);
        double hx = hingeX(facing, hinge);
        double hz = hingeZ(facing, hinge);
        double rad = Math.toRadians(rotationDegrees(facing, hinge, angle));
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        final double tMin = thickMin(hinge);
        final double tMax = thickMax(hinge);
        final int res = 16;
        final double step = 1.0D / res;
        List<AABB> boxes = new ArrayList<>();
        for (int sx = 0; sx < res; sx++) {
            for (int sz = 0; sz < res; sz++) {
                double px = dx + (sx + 0.5D) * step - hx;
                double pz = dz + (sz + 0.5D) * step - hz;
                double along = px * cos - pz * sin;
                double thick = px * sin + pz * cos;
                if (along >= 0.0D && along <= 2.0D && thick >= tMin && thick <= tMax) {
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
        SHAPES[fi][hi][angle][slot] = cached;
        return cached;
    }

    // ==================== 放置与旋转 ====================

    /** 在给定锚点按初始角度（0 度）放好整扇门。 */
    public static void placeGate(Level level, BlockPos anchor, Direction facing, DoorHingeSide hinge) {
        Block base = EndReverie.END_STONE_GATE_BLOCK.get();
        for (BlockPos p : occupiedPositions(anchor, facing, hinge, 0)) {
            int row = p.getY() - anchor.getY();
            int dx = p.getX() - anchor.getX();
            int dz = p.getZ() - anchor.getZ();
            level.setBlock(p, base.defaultBlockState()
                .setValue(FACING, facing).setValue(HINGE, hinge).setValue(ANGLE, 0)
                .setValue(SLOT, encodeSlot(row, dx, dz)), 3);
        }
    }

    public static void placeGate(Level level, BlockPos anchor, Direction facing) {
        placeGate(level, anchor, facing, DoorHingeSide.RIGHT);
    }

    /** 找出同墙面相邻、可联动的配对门（相反铰链，门洞相邻或中间隔 1 格墙柱），没有返回 null。 */
    public static BlockPos findPairedAnchor(Level level, BlockPos anchor, BlockState state) {
        if (!(state.getBlock() instanceof EndStoneGateBlock)) return null;
        Direction facing = state.getValue(FACING);
        DoorHingeSide hinge = state.getValue(HINGE);
        Direction widthDir = facing.getClockWise(); // RIGHT 铰链的展开方向
        Direction dir = hinge == DoorHingeSide.RIGHT ? widthDir : widthDir.getOpposite();
        for (int gap = 0; gap <= 1; gap++) {
            BlockPos cand = anchor.relative(dir, 3 + gap);
            BlockState cs = level.getBlockState(cand);
            if (cs.getBlock() instanceof EndStoneGateBlock
                && cs.getValue(SLOT) == ANCHOR_SLOT
                && cs.getValue(FACING) == facing
                && cs.getValue(HINGE) != hinge
                && anchorOf(cand, cs).equals(cand)) {
                return cand;
            }
        }
        return null;
    }

    /**
     * 右键把整扇门绕门轴 +45 度：占位格像活塞一样搬到新角度门板覆盖的格子。
     * 新格子有其它方块（不可替换）才阻挡；挡在门板位置的实体会被挤开。
     * 若存在配对的另一扇门，则两扇同时对称旋转并一起检查阻挡。
     */
    public static boolean rotateGate(Level level, BlockPos clicked, BlockState state, Player actor) {
        if (!(state.getBlock() instanceof EndStoneGateBlock)) return false;
        BlockPos anchor = anchorOf(clicked, state);
        BlockState anchorState = level.getBlockState(anchor);
        if (!(anchorState.getBlock() instanceof EndStoneGateBlock)) return false;
        if (!anchorOf(anchor, anchorState).equals(anchor)) return false;

        List<BlockPos> anchors = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();
        anchors.add(anchor);
        states.add(anchorState);
        BlockPos partner = findPairedAnchor(level, anchor, anchorState);
        if (partner != null) {
            anchors.add(partner);
            states.add(level.getBlockState(partner));
        }
        Set<BlockPos> anchorSet = new HashSet<>(anchors);
        int count = anchors.size();
        int[] nextAngles = new int[count];
        List<List<BlockPos>> oldLists = new ArrayList<>();
        Set<BlockPos> newSet = new HashSet<>();
        for (int i = 0; i < count; i++) {
            BlockPos a = anchors.get(i);
            BlockState s = states.get(i);
            Direction facing = s.getValue(FACING);
            DoorHingeSide hinge = s.getValue(HINGE);
            int oldAngle = s.getValue(ANGLE);
            int next = (oldAngle + 1) % 8;
            nextAngles[i] = next;
            List<BlockPos> oldPos = occupiedPositions(a, facing, hinge, oldAngle);
            oldLists.add(oldPos);
            newSet.addAll(occupiedPositions(a, facing, hinge, next));
        }

        // 方块阻挡检查：新位置只能是本门（主门或配对门）占位、空气或可替换方块
        if (!canPlaceAngles(level, anchors, states, nextAngles, anchorSet)) {
            // 继续外摆被墙挡住时（例如门在墙洞里开到 90° 后），改为直接收回关闭；已经关着就放弃
            boolean opened = false;
            for (BlockState s : states) if (s.getValue(ANGLE) != 0) opened = true;
            if (!opened) return false;
            for (int i = 0; i < count; i++) nextAngles[i] = 0;
            if (!canPlaceAngles(level, anchors, states, nextAngles, anchorSet)) return false;
        }

        // 先把新门板位置上的实体挤开（活塞式）
        for (int i = 0; i < count; i++) {
            BlockState s = states.get(i);
            pushEntities(level, anchors.get(i), s.getValue(FACING), s.getValue(HINGE), nextAngles[i]);
        }

        // 移除不再需要的旧占位格
        for (int i = 0; i < count; i++) {
            for (BlockPos p : oldLists.get(i)) {
                if (newSet.contains(p)) continue;
                BlockState bs = level.getBlockState(p);
                if (bs.getBlock() instanceof EndStoneGateBlock && anchorSet.contains(anchorOf(p, bs))) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        // 写入新占位格
        Block base = EndReverie.END_STONE_GATE_BLOCK.get();
        for (int i = 0; i < count; i++) {
            BlockPos a = anchors.get(i);
            BlockState s = states.get(i);
            Direction facing = s.getValue(FACING);
            DoorHingeSide hinge = s.getValue(HINGE);
            for (BlockPos p : occupiedPositions(a, facing, hinge, nextAngles[i])) {
                int row = p.getY() - a.getY();
                int dx = p.getX() - a.getX();
                int dz = p.getZ() - a.getZ();
                level.setBlock(p, base.defaultBlockState()
                    .setValue(FACING, facing).setValue(HINGE, hinge)
                    .setValue(ANGLE, nextAngles[i])
                    .setValue(SLOT, encodeSlot(row, dx, dz)), 3);
            }
        }
        level.playSound(null, anchor, SoundType.STONE.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.0F);
        return true;
    }

    private static boolean canPlaceAngles(Level level, List<BlockPos> anchors, List<BlockState> states,
                                         int[] angles, Set<BlockPos> anchorSet) {
        for (int i = 0; i < anchors.size(); i++) {
            BlockPos a = anchors.get(i);
            BlockState s = states.get(i);
            for (BlockPos p : occupiedPositions(a, s.getValue(FACING), s.getValue(HINGE), angles[i])) {
                BlockState bs = level.getBlockState(p);
                if (bs.getBlock() instanceof EndStoneGateBlock) {
                    if (!anchorSet.contains(anchorOf(p, bs))) return false;
                } else if (!bs.isAir() && !bs.canBeReplaced()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 把与旋转后门板（2 长 × 3 高 × 0.5 厚）重叠的实体沿门板局部坐标最近的方向推出去。 */
    private static void pushEntities(Level level, BlockPos anchor, Direction facing, DoorHingeSide hinge, int angle) {
        double rad = Math.toRadians(rotationDegrees(facing, hinge, angle));
        double ax = Math.cos(rad);
        double az = -Math.sin(rad);
        double tx = Math.sin(rad);
        double tz = Math.cos(rad);
        double hx = anchor.getX() + hingeX(facing, hinge);
        double hz = anchor.getZ() + hingeZ(facing, hinge);
        double tMin = thickMin(hinge);
        double tMax = thickMax(hinge);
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
            if (alongMax <= 0.0D || alongMin >= 2.0D || thickMax <= tMin || thickMin >= tMax) continue;
            double eps = 0.01D;
            double pushAlongNeg = -(alongMax + eps);
            double pushAlongPos = 2.0D - alongMin + eps;
            double pushThickNeg = tMin - thickMax - eps;
            double pushThickPos = tMax - thickMin + eps;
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
                for (BlockPos p : occupiedPositions(anchor, anchorState.getValue(FACING),
                        anchorState.getValue(HINGE), anchorState.getValue(ANGLE))) {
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
