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

    /** 门板会伸出锚点格 2~3 格，走区块视锥剔除会在贴近时整扇消失，改为全局提交。 */
    @Override public boolean shouldRenderOffScreen() { return true; }

    @Override public int getViewDistance() { return 96; }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.blockState == null || state.blockState.getValue(EndStoneGateBlock.SLOT) != EndStoneGateBlock.ANCHOR_SLOT) return;
        var facing = state.blockState.getValue(EndStoneGateBlock.FACING);
        var hinge = state.blockState.getValue(EndStoneGateBlock.HINGE);
        // 门轴位于锚点格靠外的一条竖边，门板从门轴沿 widthDirection 展开 2 格、高 3 格、厚 0.5 格
        float hingeX = EndStoneGateBlock.hingeX(facing, hinge);
        float hingeZ = EndStoneGateBlock.hingeZ(facing, hinge);
        float yaw = EndStoneGateBlock.rotationDegrees(facing, hinge, state.blockState.getValue(EndStoneGateBlock.ANGLE));
        pose.pushPose();
        pose.translate(hingeX, 0.0F, hingeZ);
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        // LEFT 铰链的门板厚度在局部 -Z 一侧，模型默认占 0..0.5，需往 -Z 平移半格对齐
        if (hinge == net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT) {
            pose.translate(0.0F, 0.0F, -0.5F);
        }
        // 模型为 1×1×0.5 格：X 放大到 2 格宽、Y 放大到 3 格高；厚度从门轴向后侧展开（不居中，避免贴墙时卡住）
        pose.scale(2.0F, 3.0F, 1.0F);
        Minecraft mc = Minecraft.getInstance();
        collector.submitBlockModel(pose, ItemBlockRenderTypes.getRenderType(state.blockState),
            mc.getBlockRenderer().getBlockModel(state.blockState), 1.0F, 1.0F, 1.0F,
            state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    public static class State extends BlockEntityRenderState {}
}
