package io.github.dasylound.end_reverie;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * 寒冷：冰雪女皇暴风雪 / 冰系技能施加的负面效果，持续 30 秒（600 tick）。
 *
 * <p>生效期间把目标的冻结值维持在满值（略微超出上限，抵消原版每 tick -2 的自然回落），
 * 使其始终处于「完全冻结」状态：画面出现结霜遮罩，并触发原版冰冻伤害（每 2 秒 1 点）。
 * 与原版细雪冻结不同，离开暴风雪后不会继续累积，剩余时间结束后自然解冻。
 *
 * <p>免疫规则：头戴冰原皇冠、冰雪女皇本人、以及无法被冻结的生物（雪傀儡、流浪者等，
 * {@code canFreeze()} 为假）不会获得该效果。
 */
public class ColdEffect extends MobEffect {

    /** 效果图标底色（冰蓝） */
    public static final int COLOR = 0x8FD8FF;
    /** 暴风雪施加的寒冷时长：30 秒 */
    public static final int DURATION_TICKS = 600;

    public ColdEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        if (isImmune(entity)) {
            return true;
        }
        if (entity.canFreeze()) {
            int required = entity.getTicksRequiredToFreeze();
            // 原版 aiStep 每 tick 会把冻结值 -2，这里设到 required + 2，抵消后恰好为满冻结
            entity.setTicksFrozen(required + 2);
        }
        return true;
    }

    /** 是否免疫寒冷：冰原皇冠、冰雪女皇、无法冻结的生物 */
    public static boolean isImmune(LivingEntity entity) {
        if (entity == null) {
            return true;
        }
        if (entity instanceof IceQueenEntity) {
            return true;
        }
        if (IceCrownItem.isWornBy(entity)) {
            return true;
        }
        return !entity.canFreeze();
    }

    /**
     * 给目标施加（或刷新）寒冷效果。免疫者直接跳过；已在效果中且剩余时间足够长时不重置，
     * 避免暴风雪每秒刷新导致粒子/图标不断闪烁。
     */
    public static void apply(LivingEntity entity, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive() || entity.isSpectator()) {
            return;
        }
        if (isImmune(entity)) {
            return;
        }
        Holder<MobEffect> holder = EndReverie.COLD.getHolder().orElseThrow();
        MobEffectInstance current = entity.getEffect(holder);
        if (current != null && current.getDuration() > durationTicks - 20) {
            return;
        }
        entity.addEffect(new MobEffectInstance(holder, durationTicks, 0, false, true, true));
    }
}
