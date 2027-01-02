package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.TwinTerrorEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 龙息鳞刃·孪生恐惧：红色粗体名称，耐久 10000，基础 10 点伤害 × 双击，
 * 命中挂 3 秒龙息阴燃；右键长按持续沿准星喷出 20 格龙息波（参考权杖能量波但只外推不吸附），
 * 松开后收束并在终点炸成原版末影龙龙息云、冷却从波结束开始计时，下蹲格挡后进入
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
        // 龙息波冷却从波结束开始计时：冷却期间无法重新起手
        if (player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.PASS;
        }
        // 原版长按通道：按住右键期间 isUsingItem 为真，服务端每 tick 持续倾泻龙息波
        player.startUsingItem(hand);
        if (!level.isClientSide()) {
            TwinTerrorEvents.beginBreathChannel(level, player);
        }
        return InteractionResult.CONSUME;
    }

    /** 极长使用时长：右键想按多久就按多久，龙息波与长按姿态都不会自行结束。 */
    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    /** 松手只结束长按状态，龙息波由服务端 tick 检测到不再使用后收束并开始计冷却。 */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
        return false;
    }
}
