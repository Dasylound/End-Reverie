package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 飞剑投掷体渲染器：用代行者之剑的物品模型绘制沿飞行方向前进、并绕剑身轴自转的飞剑。
 */
@OnlyIn(Dist.CLIENT)
public class ExecutorSwordProjectileRenderer
    extends EntityRenderer<ExecutorSwordProjectile, ExecutorSwordProjectileRenderer.State> {

    private static final ItemStack STACK = new ItemStack(EndReverie.EXECUTOR_SWORD.get());
    private static final float SCALE = 1.5F;

    public ExecutorSwordProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ExecutorSwordProjectile entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRot = entity.getYRot();
        state.xRot = entity.getXRot();
        // 飞行中每 tick 自转 36°；插住后停止自转，保持插入时的朝向
        state.spin = (entity.getSpinTicks() + (entity.isStuck() ? 0.0F : partialTick)) * 36.0F;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStackRenderState itemState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForNonLiving(
            itemState, STACK, ItemDisplayContext.FIXED, mc.player);
        if (itemState.isEmpty()) return;

        pose.pushPose();
        // 剑尖指向飞行方向（与剑灵飞行一致的朝向换算）
        pose.mulPose(Axis.YP.rotationDegrees(-state.yRot));
        pose.mulPose(Axis.XP.rotationDegrees(state.xRot));
        pose.mulPose(Axis.XP.rotationDegrees(90.0F));
        pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        // 绕剑身轴自转，让飞剑看起来在旋转前进
        pose.mulPose(Axis.ZP.rotationDegrees(state.spin));
        pose.scale(SCALE, SCALE, SCALE);
        itemState.submit(pose, collector, state.lightCoords, 0, 0);
        pose.popPose();
    }

    public static class State extends EntityRenderState {
        public float yRot;
        public float xRot;
        public float spin;
    }
}
