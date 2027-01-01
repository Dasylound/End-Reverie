package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.SlicedCorpseRenderer;
import io.github.dasylound.end_reverie.accessor.LivingEntityRendererAccessor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 生物渲染入口接管：被灾厄之子护符斩击击杀的生物不按原版渲染，
 * 交给 {@link SlicedCorpseRenderer} 把模型沿斩击面裁成两半分别提交（一分为二死亡动画）。
 * 同时通过 {@link LivingEntityRendererAccessor} 暴露 protected 的 {@code scale}。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin implements LivingEntityRendererAccessor {

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void endReverie$slicedCorpse(LivingEntityRenderState state, PoseStack poseStack,
                                         SubmitNodeCollector collector, CameraRenderState cameraState,
                                         CallbackInfo ci) {
        if (SlicedCorpseRenderer.trySubmit((LivingEntityRenderer) (Object) this, state, poseStack, collector, cameraState)) {
            ci.cancel();
        }
    }

    @Override
    @Invoker("scale")
    public abstract void endReverie$scale(LivingEntityRenderState state, PoseStack poseStack);
}
