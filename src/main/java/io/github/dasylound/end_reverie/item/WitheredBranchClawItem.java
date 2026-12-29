package io.github.dasylound.end_reverie.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 葬枯枝爪：十三根摧枯朽木摆成三叉戟所铸之爪，无耐久，基础 7 点伤害。
 * 左键近战有 20% 概率召出枯树；右键以枯手骨按住瞄准目标并触发枯木龙吟连携。
 * 具体机制见 {@link io.github.dasylound.end_reverie.WitheredClawEvents}。
 */
public class WitheredBranchClawItem extends Item {

    public WitheredBranchClawItem(Properties properties) {
        super(properties);
    }

    /** 红色粗体名称。 */
    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId())
            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND
            && !player.getMainHandItem().is(io.github.dasylound.end_reverie.EndReverie.WITHERED_BRANCH_CLAW.get())) {
            return InteractionResult.PASS;
        }
        return io.github.dasylound.end_reverie.WitheredClawEvents.onRightClick(level, player, hand)
            ? InteractionResult.CONSUME : InteractionResult.PASS;
    }
}
