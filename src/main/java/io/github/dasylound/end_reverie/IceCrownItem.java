package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * 冰原皇冠：击败冰雪女皇必定掉落的头盔。
 *
 * <p>装备于头部时：+4 护甲值；免疫所有冻伤（「寒冷」效果与冻结值每 tick 清除，细雪/水/暴风雪/冰系技能
 * 均无法结霜，并直接取消一切冰冻类型伤害）；
 * 并获得召唤暴风雪的能力——潜行 + 空手右键（对空气或方块）即可在自身位置召唤半径 100 格、
 * 持续 30 秒的暴风雪，冷却 60 秒。具体施放逻辑见 {@link IceCastleGuardEvents#tryCastBlizzard}。
 */
public class IceCrownItem extends Item {

    public IceCrownItem(Properties properties) {
        super(properties);
    }

    /** 生物头部是否戴着冰原皇冠 */
    public static boolean isWornBy(LivingEntity entity) {
        return entity != null && entity.getItemBySlot(EquipmentSlot.HEAD).is(EndReverie.ICE_CROWN.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.ice_crown.armor").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.ice_crown.cold").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.ice_crown.blizzard").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.ice_crown.usage").withStyle(ChatFormatting.GRAY));
    }
}
