package io.github.dasylound.end_reverie;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 苍蓝生命药水：粗制药水 + 都蓝眼眸酿造所得。
 * 饮下后永久 +2 最大生命、+1 护甲值，随玩家存档保存、死亡不消失；
 * 最多 10 次（+20 生命 / +10 护甲）。已达上限时右键不消耗物品并给出提示。
 */
public class AzureLifePotionItem extends Item {
    public AzureLifePotionItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (AzureEyesCapability.getCount(player) >= AzureEyesCapability.MAX_STACKS) {
            if (!level.isClientSide()) {
                player.displayClientMessage(
                    Component.translatable("message.end_reverie.azure_life_potion_maxed"), true);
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
