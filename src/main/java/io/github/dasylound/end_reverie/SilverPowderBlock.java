package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * 银粉方块：像红石粉一样铺在地上，相邻银粉会自动连成银粉线路（纯装饰，不导电）。
 *
 * 参照原版 RedStoneWireBlock 的实现，但简化：
 * - 四个方向属性只有 NONE / SIDE（银粉只铺顶面，不爬墙，故无 UP）；
 * - 交互框 / 碰撞框是贴地的薄层十字形（高度 1/16），不是整个方块；
 * - 相邻银粉即视为连接，形成直线 / 拐角 / 十字。
 */
public class SilverPowderBlock extends Block {

    public static final EnumProperty<RedstoneSide> NORTH = BlockStateProperties.NORTH_REDSTONE;
    public static final EnumProperty<RedstoneSide> EAST = BlockStateProperties.EAST_REDSTONE;
    public static final EnumProperty<RedstoneSide> SOUTH = BlockStateProperties.SOUTH_REDSTONE;
    public static final EnumProperty<RedstoneSide> WEST = BlockStateProperties.WEST_REDSTONE;

    public static final Map<Direction, EnumProperty<RedstoneSide>> PROPERTY_BY_DIRECTION = Map.of(
        Direction.NORTH, NORTH, Direction.EAST, EAST,
        Direction.SOUTH, SOUTH, Direction.WEST, WEST
    );

    // 薄层 shape：中心块 + 各连接方向的薄臂，高度 1/16（y: 0~1）
    private static final VoxelShape CENTER = Block.box(3.0, 0.0, 3.0, 13.0, 1.0, 13.0);
    private static final Map<Direction, VoxelShape> ARMS = Shapes.rotateHorizontal(
        Block.box(3.0, 0.0, 0.0, 13.0, 1.0, 3.0));

    public SilverPowderBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
            .setValue(NORTH, RedstoneSide.NONE)
            .setValue(EAST, RedstoneSide.NONE)
            .setValue(SOUTH, RedstoneSide.NONE)
            .setValue(WEST, RedstoneSide.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST);
    }

    /** 放置时根据四邻的银粉计算连接状态 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return updateConnections(context.getLevel(), context.getClickedPos(), this.defaultBlockState());
    }

    /** 相邻方块变化时刷新连接状态（银粉被破坏 / 新放置时触发） */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks,
                                     BlockPos pos, Direction direction, BlockPos neighborPos,
                                     BlockState neighborState, RandomSource random) {
        if (direction.getAxis().isHorizontal()) {
            EnumProperty<RedstoneSide> property = PROPERTY_BY_DIRECTION.get(direction);
            return state.setValue(property, connectsTo(neighborState) ? RedstoneSide.SIDE : RedstoneSide.NONE);
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighborState, random);
    }

    /** 薄层十字形 shape，作为交互框与碰撞框（高度仅 1/16，不是整方块） */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return buildShape(state);
    }

    @Override
    protected VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return buildShape(state);
    }

    private static VoxelShape buildShape(BlockState state) {
        VoxelShape shape = CENTER;
        for (Map.Entry<Direction, EnumProperty<RedstoneSide>> entry : PROPERTY_BY_DIRECTION.entrySet()) {
            if (state.getValue(entry.getValue()).isConnected()) {
                shape = Shapes.or(shape, ARMS.get(entry.getKey()));
            }
        }
        return shape;
    }

    /** 相邻方块是否为银粉 */
    private static boolean connectsTo(BlockState neighborState) {
        return neighborState.getBlock() instanceof SilverPowderBlock;
    }

    /** 放置时扫描四个水平邻居 */
    private static BlockState updateConnections(LevelReader level, BlockPos pos, BlockState state) {
        for (Direction direction : PROPERTY_BY_DIRECTION.keySet()) {
            BlockState neighbor = level.getBlockState(pos.relative(direction));
            state = state.setValue(PROPERTY_BY_DIRECTION.get(direction),
                connectsTo(neighbor) ? RedstoneSide.SIDE : RedstoneSide.NONE);
        }
        return state;
    }
}
