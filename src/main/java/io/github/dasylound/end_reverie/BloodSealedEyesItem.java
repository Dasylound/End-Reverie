package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 血封眼眸：可食用（满饱食度也能吃），食用后给予永久「嗜血」+ 力量 II。
 * 两个效果均为无限时长，玩家死亡时由原版清除全部效果的行为移除，即「死亡后消除」。
 * 不可叠加：等级恒定（嗜血 I / 力量 II），已有同等或更强效果时不重复施加。
 * nutrition/saturation 设为 0，饱食度只由嗜血的溢出治疗提供。
 */
public class BloodSealedEyesItem extends Item {
    public BloodSealedEyesItem(Properties properties) {
        super(properties.food(new FoodProperties(0, 0.0F, true)));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (level.isClientSide() || !(entity instanceof Player player)) return result;

        if (!player.hasEffect(VampireEffects.BLOOD_LUST.getHolder().orElseThrow())) {
            player.addEffect(new MobEffectInstance(
                VampireEffects.BLOOD_LUST.getHolder().orElseThrow(),
                MobEffectInstance.INFINITE_DURATION, 0, false, false));
        }

        MobEffectInstance strength = player.getEffect(MobEffects.STRENGTH);
        if (strength == null || strength.getAmplifier() < 1 || !strength.isInfiniteDuration()) {
            player.addEffect(new MobEffectInstance(
                MobEffects.STRENGTH, MobEffectInstance.INFINITE_DURATION, 1, false, false));
        }
        return result;
    }
}
