package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** 流血：每秒损失 2 点生命，持续 10 秒，无视护甲。 */
public class BleedingEffect extends MobEffect {

    public BleedingEffect() {
        super(MobEffectCategory.HARMFUL, 0x9E1B1B, ParticleTypes.CRIMSON_SPORE);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity living, int amplifier) {
        // 流血伤害没有归属实体，而末影仆从对召唤者的一切伤害免疫；仆从同样不吃流血跳伤
        if (living.isAlive() && !(living instanceof EndermanServantEntity)) {
            living.hurtServer(level, level.damageSources().magic(), 2.0F + amplifier);
        }
        return false;
    }
}
