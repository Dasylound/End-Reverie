package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 绯菌岩：像草方块一样覆在末地石最上层的一层绯菌地表。
 * 未来新群系的地表方块只要加入 end_reverie:crimson_fungus_ground 标签，
 * 就能同样供绯菌生长与蔓延。
 */
public class CrimsonFungusStoneBlock extends Block {
    public static final MapCodec<CrimsonFungusStoneBlock> CODEC = simpleCodec(CrimsonFungusStoneBlock::new);
    public static final TagKey<Block> FUNGUS_GROUND = BlockTags.create(
        Identifier.fromNamespaceAndPath("end_reverie", "crimson_fungus_ground"));

    public CrimsonFungusStoneBlock(Properties properties) {
        super(properties);
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    /** 是否为可供绯菌生长/蔓延的地表（标签判定，便于未来新群系扩展）。 */
    public static boolean isFungusGround(BlockState state) {
        return state.is(FUNGUS_GROUND);
    }
}
