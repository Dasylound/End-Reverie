package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** 滚动幕：龙息瓶右键静止的幕舀取一格，在副手得到球形滚动幕，最多堆叠 16。 */
public class RollingMuItem extends Item {
    public RollingMuItem(Properties properties) {
        super(properties);
    }

    /** 龙息瓶右键静止的幕 → 消耗 1 龙息瓶、移除该格幕、副手得 1 滚动幕。 */
    public static boolean scoop(Player player, Level level, BlockPos pos, InteractionHand hand) {
        if (level.isClientSide()) return false;
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(Items.DRAGON_BREATH)) return false;
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.getType().isSame(EndReverie.MU_SOURCE.get()) && !fluid.getType().isSame(EndReverie.MU_FLOWING.get())) {
            return false;
        }
        if (!fluid.isSource()) return false; // 不能是流动的幕
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        held.shrink(1);
        ItemStack offhand = player.getItemInHand(InteractionHand.OFF_HAND);
        ItemStack rolling = new ItemStack(EndReverie.ROLLING_MU.get());
        if (offhand.isEmpty()) {
            player.setItemInHand(InteractionHand.OFF_HAND, rolling);
        } else if (offhand.getItem() == EndReverie.ROLLING_MU.get() && offhand.getCount() < offhand.getMaxStackSize()) {
            offhand.grow(1);
        } else {
            player.addItem(rolling);
        }
        return true;
    }

    public static boolean onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (scoop(event.getEntity(), event.getLevel(), event.getPos(), event.getHand())) {
            event.setUseBlock(net.minecraftforge.common.util.Result.DENY);
            event.setUseItem(net.minecraftforge.common.util.Result.DENY);
            return true;
        }
        return false;
    }
}
