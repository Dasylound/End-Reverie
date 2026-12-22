package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 白天石化石像鬼的挖掘裂痕层：按原版方块 destroy_stage_0..9 的 10 个阶段，
 * 在石像本体模型上叠加同 UV 的 8×8 平铺裂纹（贴图密度与 16×16 方块面一致）。
 * 裂痕阶段由服务端同步，按住左键时与原石挖掘进度同步加深。
 */
@OnlyIn(Dist.CLIENT)
public class GargoyleCrackLayer extends RenderLayer<GargoyleRenderer.GargoyleRenderState, GargoyleModel> {

    private static final Identifier[] STAGES = new Identifier[10];
    static {
        for (int i = 0; i < STAGES.length; i++) {
            STAGES[i] = Identifier.fromNamespaceAndPath(
                EndReverie.MODID, "textures/entity/gargoyle_crack_" + i + ".png");
        }
    }

    public GargoyleCrackLayer(RenderLayerParent<GargoyleRenderer.GargoyleRenderState, GargoyleModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       GargoyleRenderer.GargoyleRenderState state, float limbSwing, float limbSwingAmount) {
        if (!state.petrified || state.crackStage <= 0) return;
        int stage = Math.min(STAGES.length - 1, state.crackStage - 1);
        poseStack.pushPose();
        // 略微外扩以避免与石像本体表面 z-fighting
        poseStack.scale(1.004F, 1.004F, 1.004F);
        collector.submitModel(this.getParentModel(), state, poseStack,
            RenderTypes.entityCutoutNoCull(STAGES[stage]),
            packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        poseStack.popPose();
    }
}
