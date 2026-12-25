package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * 嗜血：带此效果的玩家每次攻击命中生物（LivingHurtEvent，伤害计算前）回复 5% 最大生命；
 * 治疗溢出的部分按 1 点 = 1 点饱食度 + 1 点饱和度补回
 * （FoodData.eat(points, 0.5F) 经 saturationByModifier 得到 points * 0.5 * 2 = points）。
 * 只在服务端、且确实造成伤害时触发，空挥不触发；饱食/饱和已满时由 FoodData 自然封顶。
 */
public final class BloodLustEvents {
    private static final float HEAL_RATIO = 0.05F;
    private static final float SATURATION_MODIFIER = 0.5F;

    private BloodLustEvents() {}

    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        Entity source = event.getSource().getEntity();
        if (!(source instanceof Player player)) return;
        if (event.getEntity() == player) return;
        if (event.getAmount() <= 0) return;
        if (!player.hasEffect(VampireEffects.BLOOD_LUST.getHolder().orElseThrow())) return;

        float amount = player.getMaxHealth() * HEAL_RATIO;
        float missing = player.getMaxHealth() - player.getHealth();
        float healed = Math.min(amount, missing);
        if (healed > 0) player.heal(healed);

        float overflow = amount - healed;
        if (overflow <= 0) return;
        int points = Math.max(1, (int) overflow);
        FoodData food = player.getFoodData();
        food.eat(points, SATURATION_MODIFIER);
    }
}
