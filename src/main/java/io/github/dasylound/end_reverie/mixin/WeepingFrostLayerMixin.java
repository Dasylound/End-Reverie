package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.WeepingFrostHandRender;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.model.ItemTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 物品图层渲染接管：{@code ItemStackRenderState.LayerRenderState.submit} 原本会
 * pushPose → {@code ItemTransform.apply} 应用当前显示上下文的变换 → 提交烘焙好的静态模型 → popPose。
 *
 * <p>当正在渲染的是本地玩家第一人称手持的「恸哭吧，霜天中的小世界。」时，在 HEAD 直接取消原版逻辑，
 * 把该图层的 {@code transform} 交给 {@link WeepingFrostHandRender#submitFirstPerson}：由它自己应用
 * 同一个变换并绘制带部件动画的模型（中央方块自转、小方块公转）。其它显示上下文（GUI、掉落物、
 * 第三人称、物品展示框等）不受影响，继续走原版静态模型；其中实体手持上下文会顺带记录
 * {@code transform}，供 {@link WeepingFrostHandRender#submitEntityCrystals} 对齐冰晶位置。
 */
@Mixin(targets = "net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState")
public abstract class WeepingFrostLayerMixin {
    @Shadow
    private ItemTransform transform;

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void endReverie$weepingFrostFirstPerson(PoseStack poseStack, SubmitNodeCollector collector,
                                                    int light, int overlay, int outlineColor, CallbackInfo ci) {
        // 第二/第三人称实体手持：记录物品显示变换，供 RETURN 阶段补画环绕冰晶
        WeepingFrostHandRender.recordEntityTransform(this.transform);
        if (WeepingFrostHandRender.isWeepingFrostContext()) {
            WeepingFrostHandRender.submitFirstPerson(poseStack, collector, this.transform);
            ci.cancel();
        }
    }
}
