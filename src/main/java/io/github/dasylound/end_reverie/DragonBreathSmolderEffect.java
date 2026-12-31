package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/**
 * 龙息阴燃：龙息鳞刃·孪生恐惧命中时给敌人挂 3 秒，
 * 每秒造成 4 点专属「龙族伤害」（无视护甲与保护，亡灵照常扣血）；
 * 由 TwinTerrorEvents 禁止水/牛奶清除，
 * 且带有该效果的敌人对孪生恐惧使用者伤害 -30%。
 */
public class DragonBreathSmolderEffect extends MobEffect {

    public static final int DURATION_TICKS = 60; // 3 秒
    public static final float DAMAGE_PER_SECOND = 4.0F;

    public DragonBreathSmolderEffect() {
        super(MobEffectCategory.HARMFUL, 0xB3203C,
            PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F));
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity living, int amplifier) {
        if (!living.isAlive()) return false;
        if (living instanceof EndermanServantEntity) return false;
        living.hurtServer(level, TwinTerrorEvents.dragonDamageSource(level, null, null),
            TwinTerrorEvents.dragonDamageFor(living, DAMAGE_PER_SECOND + amplifier));
        level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
            living.getX(), living.getY() + living.getBbHeight() * 0.6D, living.getZ(),
            6, 0.35D, 0.45D, 0.35D, 0.01D);
        return false;
    }
}
