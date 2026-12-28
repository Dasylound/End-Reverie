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

/** 按门轴的 45 度步进旋转绘制整扇末地石大门。 */
public class EndStoneGateRenderer implements BlockEntityRenderer<EndStoneGateBlockEntity, EndStoneGateRenderer.State> {
    public EndStoneGateRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(EndStoneGateBlockEntity be, State state, float partialTick,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTick, cameraPos, overlay);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.blockState == null || state.blockState.getValue(EndStoneGateBlock.SLOT) != 0) return;
        var facing = state.blockState.getValue(EndStoneGateBlock.FACING);
        // 门轴位于锚点格靠外的一条竖边，门板从门轴沿 widthDirection 展开 2 格、高 3 格、厚 0.5 格
        float hingeX = EndStoneGateBlock.hingeX(facing);
        float hingeZ = EndStoneGateBlock.hingeZ(facing);
        float yaw = EndStoneGateBlock.facingYaw(facing)
            + state.blockState.getValue(EndStoneGateBlock.ANGLE) * 45.0F;
        pose.pushPose();
        pose.translate(hingeX, 0.0F, hingeZ);
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        // 模型为 1×1×0.5 格：X 放大到 2 格宽、Y 放大到 3 格高，厚度居中于门板平面
        pose.scale(2.0F, 3.0F, 1.0F);
        pose.translate(0.0F, 0.0F, -0.25F);
        Minecraft mc = Minecraft.getInstance();
        collector.submitBlockModel(pose, ItemBlockRenderTypes.getRenderType(state.blockState),
            mc.getBlockRenderer().getBlockModel(state.blockState), 1.0F, 1.0F, 1.0F,
            state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    public static class State extends BlockEntityRenderState {}
}
