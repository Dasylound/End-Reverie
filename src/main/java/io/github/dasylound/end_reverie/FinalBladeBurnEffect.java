package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * 终末龙息灼烧：龙炎·终末赭霆裁世左键 50% 概率挂上，持续 3 秒，
 * 每秒造成实打实的 3 点「龙族伤害」——刻意不乘龙族伤害对非龙族的 1.5 倍，
 * 也不受护甲与保护附魔减免，亡灵照常扣血；水与牛奶不可清除。
 */
public class FinalBladeBurnEffect extends MobEffect {

    public static final int DURATION_TICKS = 60; // 3 秒
    public static final float DAMAGE_PER_SECOND = 3.0F;

    public FinalBladeBurnEffect() {
        super(MobEffectCategory.HARMFUL, 0xC026D3,
            PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F));
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity living, int amplifier) {
        if (!living.isAlive()) return false;
        UUID ownerId = FinalBladeEvents.burnOwnerOf(living.getUUID());
        LivingEntity owner = ownerId == null ? null : level.getPlayerByUUID(ownerId);
        if (owner != null && TwinTerrorEvents.isFriendlyTo(ownerId, living)) return false;
        // 固定 3 点龙族伤害：不调用 dragonDamageFor，避免非龙族 1.5 倍
        living.hurtServer(level, TwinTerrorEvents.dragonDamageSource(level, null, owner),
            DAMAGE_PER_SECOND + amplifier);
        level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
            living.getX(), living.getY() + living.getBbHeight() * 0.6D, living.getZ(),
            8, 0.35D, 0.45D, 0.35D, 0.01D);
        return false;
    }
}
