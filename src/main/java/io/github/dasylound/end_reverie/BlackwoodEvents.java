package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** 黑木 → 黑木锭：手持黑木右键砂轮即可加工（消耗 1 黑木，得到 1 黑木锭）。 */
public final class BlackwoodEvents {
    private BlackwoodEvents() {}

    public static boolean onGrindstone(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return false;
        Player player = event.getEntity();
        ItemStack held = player.getMainHandItem();
        if (!held.is(EndReverie.BLACKWOOD_LOG_ITEM.get())) return false;
        if (!event.getLevel().getBlockState(event.getPos()).is(Blocks.GRINDSTONE)) return false;
        event.setUseBlock(Result.DENY);
        event.setUseItem(Result.DENY);
        if (event.getLevel() instanceof ServerLevel level) {
            if (!player.isCreative()) held.shrink(1);
            ItemStack ingot = new ItemStack(EndReverie.BLACKWOOD_INGOT.get());
            if (!player.getInventory().add(ingot)) {
                player.drop(ingot, false);
            }
            level.playSound(null, event.getPos(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return true;
    }
}
