package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.EntityRenderStateIdAccess;
import io.github.dasylound.end_reverie.SnowlandVictoryClient;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家（含 F5 看自己与其他玩家）手持图层：雪国胜利之剑处于剑灵形态时，
 * 直接在玩家专用覆盖方法入口取消，跳过整个「手臂 + 手持剑」的绘制，避免剑还握在手里。
 */
@Mixin(PlayerItemInHandLayer.class)
public abstract class PlayerHeldSwordHideMixin {
    @Inject(
        method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;"
            + "Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD"), cancellable = true)
    private void endReverie$hideVictorySwordInHand(AvatarRenderState state, ItemStackRenderState itemState,
                                                   ItemStack stack, HumanoidArm arm, PoseStack poseStack,
                                                   SubmitNodeCollector collector, int light, CallbackInfo ci) {
        int entityId = state instanceof EntityRenderStateIdAccess access ? access.endReverie$getEntityId() : -1;
        if (SnowlandVictoryClient.shouldHideHeldSword(entityId, stack)) {
            ci.cancel();
        }
    }
}
