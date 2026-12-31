package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.MoFluid;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 幕（mo）流体中的生物物理：像泥浆一样粘稠。
 * - 水平/垂直速度都强阻尼，移动迟缓；
 * - 浮力抵消大部分重力但不完全托住，静止时缓慢下沉（末影人除外，末影人静止时仍轻微上浮）；
 * - 按跳跃缓慢上潜、按潜行缓慢下潜，进出都很快被拖慢；
 * - 贴近岸边按跳跃仍能跳出去。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMoFluidMixin {
    @Shadow protected abstract double getEffectiveGravity();

    @Inject(method = "travelInFluid(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/material/FluidState;)V",
            at = @At("HEAD"), cancellable = true)
    private void endReverie$moTravel(Vec3 travelVector, FluidState fluidState, CallbackInfo ci) {
        if (!(fluidState.getType() instanceof MoFluid)) return;
        LivingEntity self = (LivingEntity) (Object) this;

        float inputSpeed = self.isSprinting() ? 0.032F : 0.022F;
        self.moveRelative(inputSpeed, travelVector);
        Vec3 v = self.getDeltaMovement();

        double gravity = this.getEffectiveGravity();
        double vy = v.y;
        vy -= gravity * 0.05D;      // 浮力抵消大部分重力
        if (self instanceof EnderMan) {
            vy += 0.006D;           // 末影人例外：静止时仍轻微上浮
        }
        if (self.isJumping()) vy += 0.030D;    // 缓慢上潜
        if (self.isShiftKeyDown()) vy -= 0.016D;  // 缓慢下潜
        vy *= 0.5D;                 // 粘稠阻尼：上下都很难加速
        vy = Mth.clamp(vy, -0.026D, 0.032D);

        double vx = v.x * 0.55D;
        double vz = v.z * 0.55D;
        self.setDeltaMovement(vx, vy, vz);
        self.move(MoverType.SELF, new Vec3(vx, vy, vz));
        self.resetFallDistance();

        // 贴岸时给一点向上的助力，避免粘稠液体里出不来
        if (self.horizontalCollision && self.isJumping()) {
            Vec3 mv = self.getDeltaMovement();
            if (self.isFree(mv.x, 0.7D, mv.z)) {
                self.setDeltaMovement(mv.x, 0.24D, mv.z);
            }
        }
        ci.cancel();
    }
}
