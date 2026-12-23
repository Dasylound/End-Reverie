package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** 按方块实体的偏移与倾角渲染执剑之柄，本体方块在区块渲染中隐藏。 */
public class BoundaryLightHiltRenderer implements BlockEntityRenderer<BoundaryLightHiltBlockEntity, BoundaryLightHiltRenderer.State> {
    public BoundaryLightHiltRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BoundaryLightHiltBlockEntity be, State state, float partialTick,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTick, cameraPos, overlay);
        state.offsetX = be.offsetX;
        state.offsetZ = be.offsetZ;
        state.yawDeg = be.yawDeg;
        state.tiltXDeg = be.tiltXDeg;
        state.tiltZDeg = be.tiltZDeg;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.blockState == null) return;
        pose.pushPose();
        pose.translate(0.5F + state.offsetX, 0.0F, 0.5F + state.offsetZ);
        pose.mulPose(Axis.YP.rotationDegrees(state.yawDeg));
        pose.mulPose(Axis.XP.rotationDegrees(state.tiltXDeg));
        pose.mulPose(Axis.ZP.rotationDegrees(state.tiltZDeg));
        pose.translate(-0.5F, 0.0F, -0.5F);
        Minecraft mc = Minecraft.getInstance();
        int color = mc.getBlockColors().getColor(state.blockState, null, null, 0);
        float r = (color >> 16 & 0xFF) / 255.0F;
        float g = (color >> 8 & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;
        // submitBlock 会再次检查 RenderShape.INVISIBLE 而跳过，直接用 submitBlockModel 绘制模型
        collector.submitBlockModel(pose, ItemBlockRenderTypes.getRenderType(state.blockState),
            mc.getBlockRenderer().getBlockModel(state.blockState), r, g, b,
            state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    public static class State extends BlockEntityRenderState {
        public float offsetX;
        public float offsetZ;
        public float yawDeg;
        public float tiltXDeg;
        public float tiltZDeg;
    }
}
