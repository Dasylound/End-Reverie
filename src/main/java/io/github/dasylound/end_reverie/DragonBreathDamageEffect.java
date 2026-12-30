package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.InstantenousMobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 龙族伤害（云载瞬间效果）：挂在孪生恐惧召唤的末影龙龙息云上，
 * 由原版 {@link net.minecraft.world.entity.AreaEffectCloud#serverTick(ServerLevel)}
 * 每 20 tick 原生调用 {@link #applyInstantenousEffect}，
 * 直击实体即云、间接攻击者即使用者，走专属 {@code end_reverie:dragon_damage} 伤害属性：
 * 无视护甲与保护、不走 HARM 药水（亡灵不反转）、非龙族生物额外 1.5 倍伤害。
 */
public class DragonBreathDamageEffect extends InstantenousMobEffect {

    public static final String DESCRIPTION_ID = "effect.end_reverie.dragon_breath_damage";

    public DragonBreathDamageEffect() {
        super(MobEffectCategory.HARMFUL, 0x8E1B33);
    }

    @Override
    protected String getOrCreateDescriptionId() {
        return DESCRIPTION_ID;
    }

    @Override
    public void applyInstantenousEffect(ServerLevel level, Entity source, Entity indirectSource,
                                        LivingEntity target, int amplifier, double healthScale) {
        if (!target.isAlive()) return;
        if (TwinTerrorEvents.isFriendlyCloud(source, target)) return;
        float amount = TwinTerrorEvents.dragonDamageFor(target,
            TwinTerrorEvents.ZONE_DAMAGE_PER_SECOND + amplifier * 2.0F);
        int prev = target.invulnerableTime;
        target.invulnerableTime = 0;
        try {
            target.hurtServer(level,
                TwinTerrorEvents.dragonDamageSource(level, source, indirectSource), amount);
        } finally {
            target.invulnerableTime = prev;
        }
        target.addEffect(new MobEffectInstance(
            EndReverie.DRAGON_BREATH_FIELD.getHolder().orElseThrow(), 25, 0, false, true));
        level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
            target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
            6, 0.35D, 0.45D, 0.35D, 0.01D);
    }
}
