package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 喋血效果：高级吸血鬼第二式召唤的蝙蝠会被给予无限时长的此效果。
 * 带此效果的蝙蝠变为敌对生物并拥有吸血能力（攻击命中回血，受「抑制吸血」时停止）。
 * 敌对判定与吸血逻辑见 {@link BloodthirstyBatEntity}。
 */
public class BloodthirstEffect extends MobEffect {
    public BloodthirstEffect() {
        super(MobEffectCategory.HARMFUL, 0xAA1122);
    }
}
