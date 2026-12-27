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

/** 枯木异象渲染器：枯树用原版枯萎灌丛的巨大化十字平面，其余用程序化枯木模型。 */
@OnlyIn(Dist.CLIENT)
public class WitheredEffectRenderer extends EntityRenderer<WitheredEffectEntity, WitheredEffectRenderer.WitheredEffectRenderState> {

    private static final Identifier WOOD_TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/withered_wood.png");
    private static final Identifier BUSH_TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/withered_bush.png");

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
        EndReverie.logInfo("[WitheredClaw] renderer baked 4 models (dead_bush cross + wood 128x128)");
    }

    @Override
    public void submit(WitheredEffectRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        boolean isTree = state.kind == WitheredEffectEntity.KIND_TREE;
        WitheredEffectModel.PartModel model = switch (state.kind) {
            case WitheredEffectEntity.KIND_HAND -> this.hand;
            case WitheredEffectEntity.KIND_VINE -> this.vine;
            case WitheredEffectEntity.KIND_DRAGON -> this.dragon;
            default -> this.tree;
        };
        poseStack.pushPose();
        if (isTree) {
            // 巨型原版枯萎灌丛：16 格基准高 × 1.15 ≈ 18.4 格，宽约 14.4 格
            float grow = 0.30F + 0.85F * state.progress;
            poseStack.scale(0.9F, grow, 0.9F);
        } else if (state.kind == WitheredEffectEntity.KIND_HAND) {
            poseStack.mulPose(Axis.XP.rotationDegrees(14.0F * (1.0F - state.progress)));
        } else if (state.kind == WitheredEffectEntity.KIND_VINE) {
            poseStack.mulPose(Axis.YP.rotationDegrees(state.progress * 210.0F));
        } else if (state.kind == WitheredEffectEntity.KIND_DRAGON) {
            // 整棵枯灌体量（翼展约 20 格、体长约 24 格）自高空俯冲砸落
            poseStack.translate(0.0F, 3.0F * state.progress, 0.0F);
            poseStack.scale(2.4F, 2.4F, 2.4F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-78.0F * state.progress));
            poseStack.mulPose(Axis.YP.rotationDegrees((1.0F - state.progress) * 45.0F));
        }
        collector.submitModel(
            model,
            state,
            poseStack,
            RenderTypes.entityCutoutNoCull(isTree ? BUSH_TEXTURE : WOOD_TEXTURE),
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
