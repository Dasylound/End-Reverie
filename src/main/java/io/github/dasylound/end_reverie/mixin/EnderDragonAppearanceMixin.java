package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.DragonMeshFactory;
import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.client.model.monster.dragon.EnderDragonModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 末影龙视觉强化：
 * 1. 模型外观整体放大 2 倍（渲染矩阵；碰撞箱由 DragonHitboxLayout + EnderDragonHitboxMixin 同步放大贴合）；
 * 2. 替换龙身贴图为黑紫红熔纹龙鳞。
 */
@Mixin(EnderDragonRenderer.class)
public abstract class EnderDragonAppearanceMixin {

    @Shadow
    @Mutable
    private EnderDragonModel model;

    /** 构造完成时直接把渲染器模型换成重铸的巨龙 mesh（不依赖 createBodyLayer 注入时机）。 */
    @Inject(
        method = "<init>(Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;)V",
        at = @At("TAIL")
    )
    private void endReverie$installCustomModel(EntityRendererProvider.Context ctx, CallbackInfo ci) {
        this.model = new EnderDragonModel(DragonMeshFactory.createRoot());
        EndReverie.logInfo("[DragonModel] custom model installed on EnderDragonRenderer");
    }

    @Redirect(
        method = "<clinit>",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/Identifier;withDefaultNamespace(Ljava/lang/String;)Lnet/minecraft/resources/Identifier;")
    )
    private static Identifier endReverie$customDragonTexture(String path) {
        if ("textures/entity/enderdragon/dragon.png".equals(path)) {
            return Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/enderdragon/dragon.png");
        }
        return Identifier.withDefaultNamespace(path);
    }

    @Inject(
        method = "submit(Lnet/minecraft/client/renderer/entity/state/EnderDragonRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER)
    )
    private void endReverie$scaleDragon(
        EnderDragonRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
        CameraRenderState camera, CallbackInfo ci) {
        poseStack.scale(2.0F, 2.0F, 2.0F);
    }
}
