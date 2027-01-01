package io.github.dasylound.end_reverie.accessor;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.LivingEntityRendererMixin} 实现：
 * 调用 LivingEntityRenderer 的 protected {@code scale(state, poseStack)}，
 * 供「一分为二」尸体渲染复刻原版实体渲染器的缩放（如史莱姆/恶魂等）。放在 mixin 包之外。
 */
public interface LivingEntityRendererAccessor {
    void endReverie$scale(LivingEntityRenderState state, PoseStack poseStack);
}
