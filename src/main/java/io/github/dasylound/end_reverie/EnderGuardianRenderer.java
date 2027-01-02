package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 末影守卫渲染器：黑红重甲贴图 ender_guardian.png。 */
@OnlyIn(Dist.CLIENT)
public class EnderGuardianRenderer extends MobRenderer<EnderGuardianEntity, EnderGuardianRenderState, EnderGuardianModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/ender_guardian.png");

    public EnderGuardianRenderer(EntityRendererProvider.Context context) {
        super(context, new EnderGuardianModel(context.bakeLayer(EnderGuardianModel.LAYER_LOCATION)), 0.8F);
    }

    @Override
    public EnderGuardianRenderState createRenderState() {
        return new EnderGuardianRenderState();
    }

    @Override
    public void extractRenderState(EnderGuardianEntity entity, EnderGuardianRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.attackTime = entity.getAttackAnim(partialTick);
        state.shielded = entity.isShielded() && entity.isAlive();
    }

    @Override
    public void submit(EnderGuardianRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);
        if (!state.shielded) return;
        poseStack.pushPose();
        poseStack.translate(0.0F, (float) EndDragonEncounterRules.GUARDIAN_SHIELD_CENTER_Y, 0.0F);
        poseStack.scale((float) EndDragonEncounterRules.GUARDIAN_SHIELD_RX,
            (float) EndDragonEncounterRules.GUARDIAN_SHIELD_RY,
            (float) EndDragonEncounterRules.GUARDIAN_SHIELD_RX);
        ShieldAuraRenderer.renderSphere(poseStack, collector, state.ageInTicks, state.lightCoords, 0.5F);
        poseStack.popPose();
    }

    @Override
    public Identifier getTextureLocation(EnderGuardianRenderState state) {
        return TEXTURE;
    }
}
