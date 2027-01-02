package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 龙刃和鸣：格挡成功后敌人受到 10 秒控制，期间无法进行任何操作，
 * 且护甲值减少 10%（ARMOR 属性 ×0.9）。
 *
 * <p>禁操作由 {@link FinalBladeEvents} 每 tick 维护：怪物/末影龙通过 {@code setNoAi(true)}
 * 冻结 AI 与移动（效果计时与击退/重力不受影响）；玩家通过输入拦截 Mixin 封锁移动与交互。
 */
public class FinalBladeResonanceEffect extends MobEffect {

    public static final int DURATION_TICKS = 200; // 10 秒
    public static final double ARMOR_REDUCTION = -0.10D;

    public FinalBladeResonanceEffect() {
        super(MobEffectCategory.HARMFUL, 0xA855F7, ParticleTypes.CRIT);
        this.addAttributeModifier(Attributes.ARMOR,
            EndReverie.id("final_blade.resonance_armor"), ARMOR_REDUCTION,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
