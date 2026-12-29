package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 绯菌：长在绯菌岩上的菌类，不主动增殖，石头硬度，铲子适宜，带小碰撞箱，掉落自身；接触幕时转化为睡菌。 */
public class CrimsonFungusBlock extends Block {
    public static final MapCodec<CrimsonFungusBlock> CODEC = simpleCodec(CrimsonFungusBlock::new);
    /** 小方块碰撞箱：水平 6/16、高 8/16。 */
    private static final VoxelShape SHAPE = Block.box(5.0, 0.0, 5.0, 11.0, 8.0, 11.0);

    public CrimsonFungusBlock(Properties properties) {
        super(properties);
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override protected boolean isRandomlyTicking(BlockState state) { return true; }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // 与幕相连的绯菌岩区域上的绯菌转化为睡菌
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.relative(dir);
            if (level.getFluidState(neighbor).getType().isSame(EndReverie.MO_SOURCE.get())
                || level.getFluidState(neighbor).getType().isSame(EndReverie.MO_FLOWING.get())) {
                level.setBlock(pos, EndReverie.SLEEPING_FUNGUS_BLOCK.get().defaultBlockState(), 3);
                return;
            }
        }
    }
}
