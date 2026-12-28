package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * 冰晶壁灯：挂在冰雪宫殿内墙上的装饰光源，亮度 15（与荧石相同），无碰撞。
 * FACING 为灯具正面朝向（背板贴墙、灯体伸向 FACING 方向）；模型朝向与形状都以「正面朝北」为基准旋转。
 */
public class IceWallLampBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<IceWallLampBlock> CODEC = BlockBehaviour.simpleCodec(IceWallLampBlock::new);

    /** 朝北（背板贴 z=15..16 的南墙，灯体向 -Z 伸出）时的形状，与方块模型一致 */
    private static final VoxelShape BASE_SHAPE = Shapes.or(
        Block.box(6.0, 5.0, 15.0, 10.0, 11.0, 16.0),
        Block.box(5.5, 4.0, 4.0, 10.5, 10.5, 9.5),
        Block.box(7.0, 1.5, 6.25, 9.0, 4.0, 7.25),
        Block.box(7.5, 10.5, 6.25, 8.5, 12.0, 7.25)
    );
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(BASE_SHAPE);

    public IceWallLampBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** 玩家放置时灯面朝向玩家（与原版熔炉一致） */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }
}
