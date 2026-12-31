package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 神龛渲染器：用雪国胜利之剑的物品模型绘制一把斜插在冰原最高方块上的长剑，
 * 剑尖向下没入下方方块约四分之一格，剑柄露出地面，每座神龛的朝向与倾角由坐标确定性决定。
 */
@OnlyIn(Dist.CLIENT)
public class SnowlandVictoryShrineRenderer
    implements BlockEntityRenderer<SnowlandVictoryShrineBlockEntity, SnowlandVictoryShrineRenderer.State> {

    private static final ItemStack SWORD_STACK = new ItemStack(EndReverie.SNOWLAND_VICTORY_SWORD.get());
    /** 长剑缩放：比剑灵跟随形态（1.15）略大，立在地面更醒目 */
    private static final float SCALE = 1.65F;

    public SnowlandVictoryShrineRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SnowlandVictoryShrineBlockEntity be, State state, float partialTick,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTick, cameraPos, overlay);
        state.yawDeg = be.yawDeg;
        state.tiltXDeg = be.tiltXDeg;
        state.tiltZDeg = be.tiltZDeg;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStackRenderState itemState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForNonLiving(
            itemState, SWORD_STACK, ItemDisplayContext.FIXED, mc.player);
        if (itemState.isEmpty()) return;

        pose.pushPose();
        // 方块坐标原点在方块最小角；剑身中心略高于方块中心，让剑尖能探进下一格方块
        pose.translate(0.5F, 0.56F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(state.yawDeg));
        // FIXED 展示下原版剑贴图斜 45°：-45° 拉成剑尖朝上，再翻 180° 变成剑尖朝下插入地面
        pose.mulPose(Axis.ZP.rotationDegrees(135.0F + state.tiltZDeg));
        pose.mulPose(Axis.XP.rotationDegrees(state.tiltXDeg));
        pose.scale(SCALE, SCALE, SCALE);
        itemState.submit(pose, collector, state.lightCoords, 0, 0);
        pose.popPose();
    }

    public static class State extends BlockEntityRenderState {
        public float yawDeg;
        public float tiltXDeg;
        public float tiltZDeg;
    }
}
