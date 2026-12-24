package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.MojunFlightVisual;
import io.github.dasylound.end_reverie.MojunItem;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称下手持物品由 ItemInHandLayer 直接提交 ItemStackRenderState，
 * 不经 ItemInHandRenderer.renderItem，因此单独在这里把御剑者手中的墨均摘掉。
 * 清空 renderState 后原方法首行 isEmpty() 即返回，手臂本身仍由人体模型正常渲染。
 */
@Mixin(ItemInHandLayer.class)
public abstract class MojunFlightThirdPersonHandMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void endReverie$hideHeldSwordInThirdPerson(
            ArmedEntityRenderState state, ItemStackRenderState renderState, ItemStack stack,
            HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector collector,
            int packedLight, CallbackInfo ci) {
        if (stack.getItem() instanceof MojunItem
            && MojunFlightVisual.shouldHideHeldForRendered(state)) {
            renderState.clear();
        }
    }
}
