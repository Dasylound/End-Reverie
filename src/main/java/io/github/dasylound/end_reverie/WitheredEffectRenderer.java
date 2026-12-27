package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 枯木异象渲染器：枯树与木龙由服务端真实方块生成，仅掌骨与枯藤用程序化模型。 */
@OnlyIn(Dist.CLIENT)
public class WitheredEffectRenderer extends EntityRenderer<WitheredEffectEntity, WitheredEffectRenderer.WitheredEffectRenderState> {

    private static final Identifier WOOD_TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/withered_wood.png");

    private final WitheredEffectModel.PartModel hand;
    private final WitheredEffectModel.PartModel vine;

    public WitheredEffectRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.hand = WitheredEffectModel.hand();
        this.vine = WitheredEffectModel.vine();
        EndReverie.logInfo("[WitheredClaw] renderer baked 2 models (hand + vine); tree/dragon are real blocks");
    }

    @Override
    public void submit(WitheredEffectRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        // 枯树（巨型金合欢原木树）与木龙（中国龙形枯木巨龙）均已在世界中放置真实方块，
        // 不再叠加任何贴图模型，避免透明裁切或模型遮挡导致看不见。
        if (state.kind == WitheredEffectEntity.KIND_TREE
            || state.kind == WitheredEffectEntity.KIND_DRAGON) return;
        WitheredEffectModel.PartModel model = state.kind == WitheredEffectEntity.KIND_VINE
            ? this.vine : this.hand;
        poseStack.pushPose();
        if (state.kind == WitheredEffectEntity.KIND_HAND) {
            poseStack.mulPose(Axis.XP.rotationDegrees(14.0F * (1.0F - state.progress)));
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(state.progress * 210.0F));
        }
        collector.submitModel(
            model,
            state,
            poseStack,
            RenderTypes.entityCutoutNoCull(WOOD_TEXTURE),
            state.lightCoords,
            OverlayTexture.NO_OVERLAY,
            state.outlineColor,
            null
        );
        poseStack.popPose();
    }

    @Override
    public WitheredEffectRenderState createRenderState() {
        return new WitheredEffectRenderState();
    }

    @Override
    public void extractRenderState(WitheredEffectEntity entity, WitheredEffectRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.kind = entity.getKind();
        state.progress = entity.getProgress();
    }

    public static class WitheredEffectRenderState extends EntityRenderState {
        public byte kind = WitheredEffectEntity.KIND_TREE;
        public float progress = 1.0F;
    }
}
