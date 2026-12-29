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
 * 且至少延伸到吸附锚点；因此「对着哪里就射向哪里」，被锁定的敌人始终悬在光柱前端。
 */
public class EndermanStaffBeamRenderer extends EntityRenderer<EndermanStaffBeamEntity, EndermanStaffBeamRenderState> {

    /** 平滑后的光束长度：命中点抖动不会让光柱忽长忽短，保持连贯释放。 */
    private float smoothedLength = 8.0F;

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
        var mc = Minecraft.getInstance();
        if (player != null) {
            Vec3 start = EndermanStaffAim.muzzle(player, partialTick);
            // 方向恒等于准星/右手指的方向，长度才平滑变化：光柱不会摇摆、忽长忽短或倒射
            Vec3 look = player.getViewVector(partialTick);
            Vec3 end = EndermanStaffAim.resolve(player, partialTick).end();
            // 光束至少延伸到吸附锚点：被锁定的敌人始终悬在可见的光柱前端
            float wanted = (float) Math.min(EndermanStaffAim.RANGE, Math.max(
                EndermanStaffAim.holdDistance(player, partialTick),
                Math.max(0.8D, end.subtract(start).dot(look))));
            smoothedLength += (wanted - smoothedLength) * 0.35F;
            Vec3 delta = look.scale(smoothedLength);
            Vec3 offset = start.subtract(entityStart);
            state.dx = (float) delta.x;
            state.dy = (float) delta.y;
            state.dz = (float) delta.z;
            state.ox = (float) offset.x;
            state.oy = (float) offset.y;
            state.oz = (float) offset.z;
        }
        // 用本地连续游戏刻驱动纹理流动，实体哪怕被重建也不会把动画拉回第 0 帧
        state.ageInTicks = (mc.level == null ? 0L : mc.level.getGameTime()) + partialTick;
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
        // 不做视锥剔除：光柱长达 30 格且起点在相机前方，剔除边缘会让它一闪一闪
        return player != null && entity.getOwnerEntityId() == player.getId();
    }
}
