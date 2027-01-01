package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.Accessories;
import io.github.dasylound.end_reverie.AccessoryType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * 灾厄之子护符：项链类饰品。
 * <ul>
 *   <li>手持右键可直接佩戴到背包界面的饰品槽（已佩戴同款时不重复佩戴）；</li>
 *   <li>佩戴后空手短按右键/左键释放无形斩击，结算逻辑见
 *       {@link io.github.dasylound.end_reverie.CalamityAmuletCombat}。</li>
 * </ul>
 */
public class CalamityChildAmuletItem extends AccessoryItem {

    public CalamityChildAmuletItem(Properties properties) {
        super(AccessoryType.NECKLACE, properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof CalamityChildAmuletItem)) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        ItemStack current = Accessories.getAccessory(player);
        if (ItemStack.isSameItemSameComponents(current, held)) return InteractionResult.PASS;

        ItemStack toEquip = held.copyWithCount(1);
        held.shrink(1);
        Accessories.setAccessory(player, toEquip);
        if (!current.isEmpty()) {
            if (!player.getInventory().add(current.copy())) {
                player.drop(current.copy(), false);
            }
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ARMOR_EQUIP_GOLD.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.calamity_child_amulet.1")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.calamity_child_amulet.2")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.calamity_child_amulet.3")
            .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, tooltip, flag);
    }
}
