package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndermanStaffEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

/**
 * 终焉末地权杖：无耐久的召唤利器。
 * 左键：近战攻击 + 背包有末影珍珠即可免伤瞬移（不消耗）并在原地留下末影仆从；下蹲左键：标记位置指引仆从。
 * 右键长按：原版「使用物品」状态驱动长矛前指模型，末影能量波常驻，把命中目标往外推并吸附锁定准星敌人；
 * 下蹲右键：消耗末影之眼召唤末影狂暴仆从。
 * 携带时三类末影人永不攻击持有者，权杖攻击目标时周围末影人转而敌视该目标。
 */
public class EndermanStaffItem extends Item {

    public EndermanStaffItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC).fireResistant().attributes(meleeAttributes()));
    }

    /** 无耐久；近战 +9 攻击伤害（玩家基础 1 + 9 = 10），攻速略慢。 */
    private static ItemAttributeModifiers meleeAttributes() {
        return ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                Item.BASE_ATTACK_DAMAGE_ID, 9.0D, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(
                Item.BASE_ATTACK_SPEED_ID, -0.4D, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND)
            .build();
    }

    /** 极长使用时长：右键想按多久就按多久，光束与长矛姿态都不会自行结束。 */
    private static final int USE_DURATION = 72000;

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide()) EndermanStaffEvents.onShiftRightClick(player, level);
            return InteractionResult.CONSUME;
        }
        // 原版长按通道：客户端/服务端同时进入使用状态，items 定义据此切换长矛前指模型
        player.startUsingItem(hand);
        if (!level.isClientSide()) EndermanStaffEvents.onRightClick(player, level);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    /** 松手只结束使用状态，光束由输入通道立即收束，不产生额外动作。 */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
        return false;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
