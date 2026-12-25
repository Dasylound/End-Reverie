package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;

/** 绯菌岩：表层覆有绯菌的末地石，只替换末地石的最上层。 */
public class CrimsonFungusStoneBlock extends Block {
    public static final MapCodec<CrimsonFungusStoneBlock> CODEC = simpleCodec(CrimsonFungusStoneBlock::new);

    public CrimsonFungusStoneBlock(Properties properties) {
        super(properties);
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
}
