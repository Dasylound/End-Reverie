package io.github.dasylound.end_reverie;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 都蓝眼眸：可食用（满饱食度也能吃），每吃一个永久 +2 最大生命、+1 护甲值，
 * 随玩家存档保存、死亡不消失；最多 10 个有效（+20 生命 / +10 护甲）。
 * 已达上限时右键不消耗物品，并给出提示。
 */
public class AzureEyesItem extends Item {
    public AzureEyesItem(Properties properties) {
        super(properties.food(new FoodProperties(0, 0.0F, true)));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (AzureEyesCapability.getCount(player) >= AzureEyesCapability.MAX_STACKS) {
            if (!level.isClientSide()) {
                player.displayClientMessage(
                    Component.translatable("message.end_reverie.azure_eyes_maxed"), true);
            }
            return InteractionResult.FAIL;
        }
        return super.use(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (!level.isClientSide() && entity instanceof Player player) {
            AzureEyesCapability.tryConsume(player);
        }
        return result;
    }
}
