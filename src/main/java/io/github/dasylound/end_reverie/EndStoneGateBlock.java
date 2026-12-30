package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 末地石大门：单扇高 3 宽 2（2 列 × 3 行共 6 格），可并排成对。
 * 右键一次推开 45 度，未被阻挡时可连续旋转一整圈；硬度同石头，需精准采集否则破坏不掉落。
 * 门板本体由方块实体渲染器按 ANGLE 旋转绘制，6 格只占用位置、不渲染网格模型；
 * 碰撞箱按当前角度实时计算（门板厚 0.5 贴在门轴后侧，旋转后离开的格不再阻挡）。
 */
public class EndStoneGateBlock extends Block implements EntityBlock {
    public static final MapCodec<EndStoneGateBlock> CODEC = simpleCodec(EndStoneGateBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 0..7 对应 0..315 度，每次右键 +45 度。 */
    public static final IntegerProperty ANGLE = IntegerProperty.create("angle", 0, 7);
    /** 2 列 × 3 行：col = slot % 2，row = slot / 2；slot 0 为门轴所在左下格。 */
    public static final IntegerProperty SLOT = IntegerProperty.create("slot", 0, 5);
    private static final boolean[] REMOVING = new boolean[1];
    private static final VoxelShape[][][] SHAPES = new VoxelShape[6][8][6];

    public EndStoneGateBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
            .setValue(FACING, Direction.NORTH).setValue(ANGLE, 0).setValue(SLOT, 0));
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

    /** 按门的角度把旋转后的门板（宽 2、高 3、厚 0.5）裁到本格内，生成对应碰撞箱。 */
    private static VoxelShape shapeFor(Direction facing, int angle, int slot) {
        int fi = facing.ordinal();
        VoxelShape cached = SHAPES[fi][angle][slot];
        if (cached != null) return cached;
        Direction wd = widthDirection(facing);
        int cellX = (slot % 2) * wd.getStepX();
        int cellZ = (slot % 2) * wd.getStepZ();
        double hx = hingeX(facing);
        double hz = hingeZ(facing);
        double rad = Math.toRadians(facingYaw(facing) + angle * 45.0F);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        final int res = 16;
        List<AABB> boxes = new ArrayList<>();
        double step = 1.0D / res;
        for (int sx = 0; sx < res; sx++) {
            for (int sz = 0; sz < res; sz++) {
                double px = cellX + (sx + 0.5D) * step - hx;
                double pz = cellZ + (sz + 0.5D) * step - hz;
                double lx = px * cos - pz * sin;
                double lz = px * sin + pz * cos;
                if (lx >= 0.0D && lx <= 2.0D && lz >= 0.0D && lz <= 0.5D) {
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

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EndStoneGateBlockEntity(pos, state);
    }

    /** 门板展开方向（局部 +X）。 */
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

    /** 门轴在锚点格（slot 0）内的局部 X 坐标。 */
    public static float hingeX(Direction facing) {
        return 0.5F - 0.5F * widthDirection(facing).getStepX();
    }

    /** 门轴在锚点格（slot 0）内的局部 Z 坐标。 */
    public static float hingeZ(Direction facing) {
        return 0.5F - 0.5F * widthDirection(facing).getStepZ();
    }

    /** 由任意一格定位该扇门的门轴左下格（slot 0）。 */
    public static BlockPos anchorOf(BlockPos pos, BlockState state) {
        int slot = state.getValue(SLOT);
        int col = slot % 2;
        int row = slot / 2;
        return pos.relative(widthDirection(state.getValue(FACING)).getOpposite(), col).below(row);
    }

    /** 6 个占位格相对门轴的偏移。 */
    public static BlockPos[] gateOffsets(BlockState state) {
        Direction right = widthDirection(state.getValue(FACING));
        BlockPos[] out = new BlockPos[6];
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 2; col++) {
                out[row * 2 + col] = new BlockPos(0, row, 0).relative(right, col);
            }
        }
        return out;
    }

    /** 右键旋转整扇门 +45 度；被方块或其它实体挡住则不转（不把点击者自己算作阻挡），返回是否成功。 */
    public static boolean rotateGate(Level level, BlockPos clicked, BlockState state, Player actor) {
        if (!(state.getBlock() instanceof EndStoneGateBlock)) return false;
        BlockPos anchor = anchorOf(clicked, state);
        BlockState anchorState = level.getBlockState(anchor);
        if (!(anchorState.getBlock() instanceof EndStoneGateBlock)) return false;
        int next = (anchorState.getValue(ANGLE) + 1) % 8;
        if (isBlocked(level, anchor, anchorState, next, actor)) return false;
        for (BlockPos off : gateOffsets(anchorState)) {
            BlockPos p = anchor.offset(off);
            if (level.getBlockState(p).getBlock() instanceof EndStoneGateBlock) {
                level.setBlock(p, level.getBlockState(p).setValue(ANGLE, next), 3);
            }
        }
        level.playSound(null, anchor, SoundType.STONE.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.0F);
        return true;
    }

    /** 检查旋转后的门板（2 格长 × 3 格高 × 0.5 格厚）是否碰到非本门方块或其它生物。 */
    private static boolean isBlocked(Level level, BlockPos anchor, BlockState state, int angle, Player actor) {
        Direction facing = state.getValue(FACING);
        double rad = Math.toRadians(facingYaw(facing) + angle * 45.0F);
        double dx = Math.cos(rad);
        double dz = -Math.sin(rad);
        double tx = Math.sin(rad);
        double tz = Math.cos(rad);
        double hx = anchor.getX() + hingeX(facing);
        double hz = anchor.getZ() + hingeZ(facing);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (double along = 0.05D; along <= 1.95D; along += 0.1D) {
            for (double thick = 0.05D; thick <= 0.46D; thick += 0.15D) {
                for (double y = 0.25D; y <= 2.75D; y += 0.5D) {
                    cursor.set(Math.floor(hx + dx * along + tx * thick),
                        Math.floor(anchor.getY() + y),
                        Math.floor(hz + dz * along + tz * thick));
                    BlockState bs = level.getBlockState(cursor);
                    if (bs.getBlock() instanceof EndStoneGateBlock) continue;
                    if (!bs.isAir() && !bs.canBeReplaced()) return true;
                }
            }
        }
        AABB search = new AABB(hx - 2.3D, anchor.getY(), hz - 2.3D,
            hx + 2.3D, anchor.getY() + 3.0D, hz + 2.3D);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, search,
                e -> e.isAlive() && e != actor)) {
            AABB box = entity.getBoundingBox();
            double cx = (box.minX + box.maxX) * 0.5D - hx;
            double cz = (box.minZ + box.maxZ) * 0.5D - hz;
            double halfX = (box.maxX - box.minX) * 0.5D;
            double halfZ = (box.maxZ - box.minZ) * 0.5D;
            double alongCenter = cx * dx + cz * dz;
            double alongHalf = Math.abs(dx) * halfX + Math.abs(dz) * halfZ;
            double acrossCenter = cx * tx + cz * tz;
            double acrossHalf = Math.abs(tx) * halfX + Math.abs(tz) * halfZ;
            boolean overlapAlong = alongCenter + alongHalf > 0.0D && alongCenter - alongHalf < 2.0D;
            boolean overlapAcross = acrossCenter + acrossHalf > 0.0D && acrossCenter - acrossHalf < 0.5D;
            boolean overlapY = box.maxY > anchor.getY() && box.minY < anchor.getY() + 3.0D;
            if (overlapAlong && overlapAcross && overlapY) return true;
        }
        return false;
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
                for (BlockPos off : gateOffsets(anchorState)) {
                    BlockPos p = anchor.offset(off);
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
