package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 石化石像鬼方块实体渲染器：复用白天石化的 {@link GargoyleModel}（29 cube）与灰石贴图
 * {@code gargoyle_stone.png}，变换链与 {@link GargoyleRenderer} 完全一致，使石像脚底落在方块底面。
 * 挖掘裂纹通过 {@link BlockEntityRenderState#breakProgress} 直接叠加到石像模型上。
 */
@OnlyIn(Dist.CLIENT)
public class PetrifiedGargoyleBlockEntityRenderer
    implements BlockEntityRenderer<PetrifiedGargoyleBlockEntity, PetrifiedGargoyleBlockEntityRenderer.PetrifiedRenderState> {

    private static final Identifier STONE_TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/gargoyle_stone.png");
    // GargoyleModel.setupAnim 为空，不读取 state 字段，仅作为 submitModel 的泛型载体
    private static final LivingEntityRenderState DUMMY_STATE = new LivingEntityRenderState();

    private final GargoyleModel model;

    public static class PetrifiedRenderState extends BlockEntityRenderState {
        public float yRot;
    }

    public PetrifiedGargoyleBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.model = new GargoyleModel(context.bakeLayer(GargoyleModel.LAYER_LOCATION));
    }

    @Override
    public PetrifiedRenderState createRenderState() {
        return new PetrifiedRenderState();
    }

    @Override
    public void extractRenderState(PetrifiedGargoyleBlockEntity be, PetrifiedRenderState state,
                                   float partialTick, Vec3 cameraPos,
                                   net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTick, cameraPos, overlay);
        state.yRot = be.getYRot();
    }

    @Override
    public void submit(PetrifiedRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        // 方块 BE 的 PoseStack 原点在方块角，先移到方块中心底面（对应实体脚底）
        poseStack.translate(0.5F, 0.0F, 0.5F);
        // 与 LivingEntityRenderer.setupRotations / submit 完全一致的变换链
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.yRot));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        RenderType renderType = RenderTypes.entityCutoutNoCull(STONE_TEXTURE);
        collector.submitModel(this.model, DUMMY_STATE, poseStack, renderType,
            state.lightCoords, OverlayTexture.NO_OVERLAY, 0, state.breakProgress);
        poseStack.popPose();
    }
}
