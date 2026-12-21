package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 抑制吸血效果：下级吸血鬼带有此效果时，攻击不再回血。
 * 银剑命中后施加 30 秒。
 */
public class SuppressLifestealEffect extends MobEffect {
    public SuppressLifestealEffect() {
        super(MobEffectCategory.HARMFUL, 0xFF5555);
    }
}
