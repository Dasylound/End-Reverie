package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** 渊海滞流：水流缠身，移动速度直接减少 80%（最终仅剩 20%）。 */
public class AbyssalSlowEffect extends MobEffect {

    public AbyssalSlowEffect() {
        super(MobEffectCategory.HARMFUL, 0x2E9BD6, ParticleTypes.SPLASH);
        this.addAttributeModifier(
            Attributes.MOVEMENT_SPEED,
            EndReverie.id("abyssal_slow"),
            -0.8D,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
    }
}
