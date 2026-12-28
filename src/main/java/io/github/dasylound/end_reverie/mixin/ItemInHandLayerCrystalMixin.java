package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.EntityRenderStateIdAccess;
import io.github.dasylound.end_reverie.WeepingFrostHandRender;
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
 * 第二/第三人称（其他玩家看施法者、或自己按 F5 看自己）手持武器图层：
 * 在 {@code ItemInHandLayer.submitArmWithItem} 前后标记当前实体 id，
 * 并让 {@link WeepingFrostHandRender} 在物品模型空间内补画环绕冰晶。
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerCrystalMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void endReverie$beginEntityHand(ArmedEntityRenderState state, ItemStackRenderState itemState,
                                            ItemStack stack, HumanoidArm arm, PoseStack poseStack,
                                            SubmitNodeCollector collector, int light, CallbackInfo ci) {
        int entityId = state instanceof EntityRenderStateIdAccess access ? access.endReverie$getEntityId() : -1;
        WeepingFrostHandRender.beginEntityRendering(entityId);
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void endReverie$submitEntityCrystals(ArmedEntityRenderState state, ItemStackRenderState itemState,
                                                 ItemStack stack, HumanoidArm arm, PoseStack poseStack,
                                                 SubmitNodeCollector collector, int light, CallbackInfo ci) {
        WeepingFrostHandRender.submitEntityCrystals(poseStack, collector, stack);
        WeepingFrostHandRender.endEntityRendering();
    }
}
