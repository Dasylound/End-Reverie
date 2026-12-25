package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;

/** 睡菌：与幕相连的绯菌岩区域上的绯菌转化而来，不恐吓末影类生物，反而小概率吸引它们靠近。 */
public class SleepingFungusBlock extends Block {
    public static final MapCodec<SleepingFungusBlock> CODEC = simpleCodec(SleepingFungusBlock::new);

    public SleepingFungusBlock(Properties properties) {
        super(properties);
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
}
