package io.github.dasylound.end_reverie.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/**
 * 弹反长钺：长柄大钺，右键格挡在身前（BLOCK 动画），
 * 被击中时完全反弹伤害并跃起至四格高；高空左键命中触发风爆。
 */
public class ParryHalberdItem extends Item {

    public ParryHalberdItem(Properties properties) {
        super(properties);
    }

    /** 右键进入格挡状态，武器横在身前。 */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BLOCK;
    }
}
