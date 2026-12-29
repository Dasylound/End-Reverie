package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/** 一次放置整扇 3 高 × 2 宽的末地石大门。 */
public class EndStoneGateItem extends BlockItem {
    public EndStoneGateItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Direction facing = context.getHorizontalDirection();
        BlockPos anchor = context.getClickedPos().above();
        if (!canPlaceGate(level, anchor, facing)) return InteractionResult.FAIL;
        BlockState base = EndReverie.END_STONE_GATE_BLOCK.get().defaultBlockState().setValue(EndStoneGateBlock.FACING, facing);
        Direction right = EndStoneGateBlock.widthDirection(facing);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 2; col++) {
                BlockPos pos = anchor.above(row).relative(right, col);
                level.setBlock(pos, base.setValue(EndStoneGateBlock.SLOT, row * 2 + col), 3);
            }
        }
        level.playSound(null, anchor, SoundType.STONE.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        ItemStack stack = context.getItemInHand();
        if (!context.getPlayer().isCreative()) stack.consume(1, context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    private static boolean canPlaceGate(Level level, BlockPos anchor, Direction facing) {
        if (anchor.getY() + 3 >= level.getMaxY() - 1) return false;
        Direction right = EndStoneGateBlock.widthDirection(facing);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 2; col++) {
                BlockPos pos = anchor.above(row).relative(right, col);
                if (!level.getBlockState(pos).canBeReplaced()) return false;
            }
        }
        return true;
    }
}
