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
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 剑灵渲染器：用旧版剑型贴图的物品模型（{@code item/handheld}）绘制浮空长剑。
 * <ul>
 *   <li>跟随：竖立在主人右侧前方，随呼吸上下浮动，剑面朝向镜头；</li>
 *   <li>格挡：放大并挡在主人受击方向身前；</li>
 *   <li>飞行：剑尖始终指向目标方向，不自转。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class SnowlandVictorySwordRenderer
    extends EntityRenderer<SnowlandVictorySwordEntity, SnowlandVictorySwordRenderer.SwordRenderState> {

    private static final ItemStack FALLBACK_STACK = new ItemStack(EndReverie.SNOWLAND_VICTORY_SWORD.get());

    public SnowlandVictorySwordRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public SwordRenderState createRenderState() {
        return new SwordRenderState();
    }

    @Override
    public void extractRenderState(SnowlandVictorySwordEntity entity, SwordRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.swordState = entity.getSwordState();
        state.age = entity.tickCount + partialTick;
        state.yRot = entity.getYRot();
        state.xRot = entity.getXRot();
        state.lockedTargetId = entity.getLockedTargetId();
    }

    @Override
    public void submit(SwordRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState cameraState) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStackRenderState itemState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForNonLiving(
            itemState, FALLBACK_STACK, ItemDisplayContext.FIXED, mc.player);
        if (itemState.isEmpty()) return;

        poseStack.pushPose();
        // 实体坐标即剑身中心（跟随上下浮动已体现在实体位置中）
        if (state.swordState == SnowlandVictorySwordEntity.STATE_STRIKE) {
            // 飞向目标：剑尖始终指向目标（实体 yRot/xRot 即「当前位置 -> 目标中心」方向），全程不自转
            poseStack.mulPose(Axis.YP.rotationDegrees(-state.yRot));
            poseStack.mulPose(Axis.XP.rotationDegrees(state.xRot));
            // 把剑尖(+Y)翻到 +Z 朝向目标，并让剑面保持竖直（宽度轴沿上下）
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            float scale = 1.15F;
            poseStack.scale(scale, scale, scale);
        } else {
            // 跟随 / 格挡：剑尖朝上竖直漂浮在玩家身侧，随呼吸轻轻摆动；格挡时略微放大
            float tilt = Mth.sin(state.age * 0.09F) * 4.0F;
            poseStack.mulPose(Axis.YP.rotationDegrees(-state.yRot));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0F + tilt));
            if (state.swordState == SnowlandVictorySwordEntity.STATE_BLOCK) {
                poseStack.mulPose(Axis.XP.rotationDegrees(6.0F));
            }
            float scale = state.swordState == SnowlandVictorySwordEntity.STATE_BLOCK ? 1.45F : 1.15F;
            poseStack.scale(scale, scale, scale);
        }
        itemState.submit(poseStack, collector, state.lightCoords, 0, 0);
        poseStack.popPose();
    }

    public static class SwordRenderState extends EntityRenderState {
        public byte swordState = SnowlandVictorySwordEntity.STATE_FOLLOW;
        public float age;
        public float yRot;
        public float xRot;
        public int lockedTargetId = -1;
    }
}
