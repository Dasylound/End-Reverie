package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 末影能量波渲染器：直接调用原版末影龙复活时的白色光束绘制
 * {@link EnderDragonRenderer#submitCrystalBeams}，从权杖持有者眼睛射向其准星指向的位置。
 */
public class EndermanStaffBeamRenderer extends EntityRenderer<EndermanStaffBeamEntity, EndermanStaffBeamRenderState> {

    public EndermanStaffBeamRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public EndermanStaffBeamRenderState createRenderState() {
        return new EndermanStaffBeamRenderState();
    }

    @Override
    public void extractRenderState(EndermanStaffBeamEntity entity, EndermanStaffBeamRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        var player = Minecraft.getInstance().player;
        if (player != null) {
            // submitCrystalBeams 内部 translate(0, 2, 0)，服务端把实体放在「权杖点 - 2」，
            // 因此光柱真实起点就是权杖发射点，而非玩家眼睛。
            Vec3 start = entity.getPosition(partialTick).add(0.0D, 2.0D, 0.0D);
            HitResult hit = player.pick(30.0F, partialTick, false);
            Vec3 end = hit.getType() == HitResult.Type.BLOCK
                ? hit.getLocation()
                : start.add(player.getViewVector(partialTick).scale(14.0D));
            Vec3 delta = end.subtract(start);
            state.dx = (float) delta.x;
            state.dy = (float) delta.y;
            state.dz = (float) delta.z;
        }
        state.ageInTicks = entity.getAge() + partialTick;
    }

    @Override
    public void submit(EndermanStaffBeamRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState cameraState) {
        poseStack.pushPose();
        EnderDragonRenderer.submitCrystalBeams(
            state.dx, state.dy, state.dz, state.ageInTicks,
            poseStack, collector, state.lightCoords);
        poseStack.popPose();
        super.submit(state, poseStack, collector, cameraState);
    }

    @Override
    public boolean shouldRender(EndermanStaffBeamEntity entity, Frustum frustum,
                                double x, double y, double z) {
        var player = Minecraft.getInstance().player;
        return player != null && entity.getOwnerEntityId() == player.getId()
            && frustum.isVisible(entity.getBoundingBox().inflate(32.0D));
    }
}
