package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 绯菌：长在绯菌岩上的菌类，不主动增殖，适宜用剑采集，掉落自身；接触幕时转化为睡菌。 */
public class CrimsonFungusBlock extends Block {
    public static final MapCodec<CrimsonFungusBlock> CODEC = simpleCodec(CrimsonFungusBlock::new);

    public CrimsonFungusBlock(Properties properties) {
        super(properties);
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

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
