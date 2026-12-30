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
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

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
        // 潜行放置为 LEFT 铰链，不潜行为 RIGHT，方便手动放成对门
        DoorHingeSide hinge = context.getPlayer() != null && context.getPlayer().isShiftKeyDown()
            ? DoorHingeSide.LEFT : DoorHingeSide.RIGHT;
        if (!canPlaceGate(level, anchor, facing, hinge)) return InteractionResult.FAIL;
        EndStoneGateBlock.placeGate(level, anchor, facing, hinge);
        level.playSound(null, anchor, SoundType.STONE.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        ItemStack stack = context.getItemInHand();
        if (!context.getPlayer().isCreative()) stack.consume(1, context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    private static boolean canPlaceGate(Level level, BlockPos anchor, Direction facing, DoorHingeSide hinge) {
        if (anchor.getY() + 3 >= level.getMaxY() - 1) return false;
        for (BlockPos pos : EndStoneGateBlock.occupiedPositions(anchor, facing, hinge, 0)) {
            if (!level.getBlockState(pos).canBeReplaced()) return false;
        }
        return true;
    }
}
