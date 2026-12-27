package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 枯木异象渲染器：按 kind 选择枯树 / 枯手骨 / 枯藤 / 木龙的程序化模型。 */
@OnlyIn(Dist.CLIENT)
public class WitheredEffectRenderer extends EntityRenderer<WitheredEffectEntity, WitheredEffectRenderer.WitheredEffectRenderState> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/withered_wood.png");

    private final WitheredEffectModel.PartModel tree;
    private final WitheredEffectModel.PartModel hand;
    private final WitheredEffectModel.PartModel vine;
    private final WitheredEffectModel.PartModel dragon;

    public WitheredEffectRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.tree = WitheredEffectModel.tree();
        this.hand = WitheredEffectModel.hand();
        this.vine = WitheredEffectModel.vine();
        this.dragon = WitheredEffectModel.dragon();
    }

    @Override
    public void submit(WitheredEffectRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        WitheredEffectModel.PartModel model = switch (state.kind) {
            case WitheredEffectEntity.KIND_HAND -> this.hand;
            case WitheredEffectEntity.KIND_VINE -> this.vine;
            case WitheredEffectEntity.KIND_DRAGON -> this.dragon;
            default -> this.tree;
        };
        poseStack.pushPose();
        if (state.kind == WitheredEffectEntity.KIND_TREE) {
            float grow = 0.2F + 0.8F * state.progress;
            poseStack.scale(1.0F, grow, 1.0F);
        } else if (state.kind == WitheredEffectEntity.KIND_VINE) {
            poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(state.progress * 180.0F));
        } else if (state.kind == WitheredEffectEntity.KIND_DRAGON) {
            poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-18.0F * (1.0F - state.progress)));
        }
        collector.submitModel(
            model,
            state,
            poseStack,
            model.renderType(TEXTURE),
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
