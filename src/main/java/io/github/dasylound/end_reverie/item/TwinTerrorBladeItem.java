package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.TwinTerrorEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 龙息鳞刃·孪生恐惧：红色粗体名称，耐久 10000，基础 10 点伤害 × 双击，
 * 命中挂 3 秒龙息阴燃；右键沿准星喷出 20 格龙息波（参考权杖能量波但只外推不吸附），
 * 抵达终点炸成原版末影龙龙息云，下蹲格挡后进入
 * 5 秒左 / 右互斥强化，背后虚影仅在非手持展示上下文中可见。
 */
public class TwinTerrorBladeItem extends Item {

    public TwinTerrorBladeItem(Properties properties) {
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
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get())) {
            return InteractionResult.PASS;
        }
        if (hand != InteractionHand.MAIN_HAND
            && player.getMainHandItem().is(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get())) {
            return InteractionResult.PASS;
        }
        return TwinTerrorEvents.fireBreathWave(level, player, stack)
            ? InteractionResult.CONSUME : InteractionResult.PASS;
    }
}
