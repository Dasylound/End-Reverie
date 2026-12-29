package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** 黑木鼓包：有概率长在黑木枝干尽头，不会被树叶包裹；右键固定发出鼓的音效。 */
public class BlackwoodBurlBlock extends Block {
    public static final MapCodec<BlackwoodBurlBlock> CODEC = simpleCodec(BlackwoodBurlBlock::new);

    public BlackwoodBurlBlock(Properties properties) {
        super(properties);
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            level.playSound(null, pos, EndReverie.BLACKWOOD_DRUM.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }
}
