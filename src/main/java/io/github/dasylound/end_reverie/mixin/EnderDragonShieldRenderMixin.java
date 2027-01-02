package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.DragonRenderStateShield;
import io.github.dasylound.end_reverie.DragonShieldAccess;
import io.github.dasylound.end_reverie.EndDragonEncounterRules;
import io.github.dasylound.end_reverie.ShieldAuraRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 末影龙处于锁血无敌时，在外围渲染一层半透明能量护盾球（椭球贴合 2 倍模型体型）。 */
@Mixin(EnderDragonRenderer.class)
public abstract class EnderDragonShieldRenderMixin {

    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;Lnet/minecraft/client/renderer/entity/state/EnderDragonRenderState;F)V",
        at = @At("TAIL")
    )
    private void endReverie$extractShield(EnderDragon dragon, EnderDragonRenderState state,
                                          float partialTick, CallbackInfo ci) {
        ((DragonRenderStateShield) state).endReverie$setShielded(
            dragon.isAlive() && ((DragonShieldAccess) dragon).endReverie$isShielded());
    }

    @Inject(
        method = "submit(Lnet/minecraft/client/renderer/entity/state/EnderDragonRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
        at = @At("RETURN")
    )
    private void endReverie$renderShield(EnderDragonRenderState state, PoseStack poseStack,
                                         SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        if (!((DragonRenderStateShield) state).endReverie$isShielded()) return;
        poseStack.pushPose();
        poseStack.translate(0.0F, (float) EndDragonEncounterRules.DRAGON_SHIELD_CENTER_Y, 0.0F);
        poseStack.scale((float) EndDragonEncounterRules.DRAGON_SHIELD_RX,
            (float) EndDragonEncounterRules.DRAGON_SHIELD_RY,
            (float) EndDragonEncounterRules.DRAGON_SHIELD_RZ);
        ShieldAuraRenderer.renderSphere(poseStack, collector, state.ageInTicks, state.lightCoords, 0.42F);
        poseStack.popPose();
    }
}
