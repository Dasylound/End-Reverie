package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 「重力」：末影手里剑命中附加，1 秒 1 级，期间持续把目标向下拽。 */
public class GravityEffect extends MobEffect {

    public GravityEffect() {
        super(MobEffectCategory.HARMFUL, 0x9B30FF, ParticleTypes.PORTAL);
    }
}
