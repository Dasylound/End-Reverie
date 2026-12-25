package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * 绯菌岩：像草方块一样覆在末地石最上层的一层绯菌地表。
 * 未来新群系的地表方块只要加入 end_reverie:crimson_fungus_ground 标签，
 * 就能同样供绯菌生长与蔓延。
 */
public class CrimsonFungusStoneBlock extends Block {
    public static final MapCodec<CrimsonFungusStoneBlock> CODEC = simpleCodec(CrimsonFungusStoneBlock::new);
    public static final TagKey<Block> FUNGUS_GROUND = BlockTags.create(
        Identifier.fromNamespaceAndPath("end_reverie", "crimson_fungus_ground"));
    /** 水平四朝向（外观暂不区分，为后续机制预留）。 */
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public CrimsonFungusStoneBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    /** 是否为可供绯菌生长/蔓延的地表（标签判定，便于未来新群系扩展）。 */
    public static boolean isFungusGround(BlockState state) {
        return state.is(FUNGUS_GROUND);
    }
}
