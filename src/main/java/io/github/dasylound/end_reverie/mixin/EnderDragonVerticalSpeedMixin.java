package io.github.dasylound.end_reverie.mixin;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonChargePlayerPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 修正末影龙飞行时的竖直速度系数，让俯冲与升降恢复正常：
 * 原版 {@code EnderDragon.aiStep} 里飞行导向把竖直速度增量写成了 {@code dy * 0.01}
 * （Mojang 笔误，意图是 0.1），竖直响应只有水平方向的百分之一，导致俯冲几乎只能平飞、砸不到人。
 * 现按需求改为：俯冲（CHARGING_PLAYER）阶段 0.1；其余飞行阶段 0.05。
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonVerticalSpeedMixin {

    @ModifyConstant(method = "aiStep", constant = @Constant(doubleValue = 0.01D))
    private double endReverie$verticalSpeedFactor(double original) {
        EnderDragon self = (EnderDragon) (Object) this;
        boolean diving = self.getPhaseManager().getCurrentPhase() instanceof DragonChargePlayerPhase;
        return diving ? 0.1D : 0.05D;
    }
}
