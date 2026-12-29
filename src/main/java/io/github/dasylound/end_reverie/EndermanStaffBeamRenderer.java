package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.phys.Vec3;

/**
 * 末影能量波渲染器：直接调用原版末影龙复活时的白色光束绘制
 * {@link EnderDragonRenderer#submitCrystalBeams}。
 * 起点是客户端本地算出的杖首（零延迟跟随长矛姿态），终点是准星射线真正命中的方块/实体，
 * 因此「对着哪里就射向哪里」，且光线始终从武器发出来。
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
        // submitCrystalBeams 内部 translate(0, 2, 0)，服务端把实体放在「杖首 - 2」
        Vec3 entityStart = entity.getPosition(partialTick).add(0.0D, 2.0D, 0.0D);
        if (player != null) {
            Vec3 start = EndermanStaffAim.muzzle(player, partialTick);
            Vec3 end = EndermanStaffAim.resolve(player, partialTick).end();
            Vec3 delta = end.subtract(start);
            // 贴脸瞄准时命中点可能落在杖首之后，给一个最短前向长度，光线绝不倒射
            if (delta.dot(player.getViewVector(partialTick)) < 0.30D) {
                delta = player.getViewVector(partialTick).scale(0.30D);
            }
            Vec3 offset = start.subtract(entityStart);
            state.dx = (float) delta.x;
            state.dy = (float) delta.y;
            state.dz = (float) delta.z;
            state.ox = (float) offset.x;
            state.oy = (float) offset.y;
            state.oz = (float) offset.z;
        }
        state.ageInTicks = entity.getAge() + partialTick;
    }

    @Override
    public void submit(EndermanStaffBeamRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState cameraState) {
        poseStack.pushPose();
        poseStack.translate(state.ox, state.oy, state.oz);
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
            && frustum.isVisible(entity.getBoundingBox().inflate(EndermanStaffAim.RANGE + 2.0D));
    }
}
