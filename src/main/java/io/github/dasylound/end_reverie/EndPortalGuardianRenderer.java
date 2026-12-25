package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 末影守门人渲染器：Blockbench 贴图 #9 导出为 end_portal_guardian.png。 */
@OnlyIn(Dist.CLIENT)
public class EndPortalGuardianRenderer extends MobRenderer<EndPortalGuardianEntity, GuardianRenderState, EndPortalGuardianModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/end_portal_guardian.png");

    public EndPortalGuardianRenderer(EntityRendererProvider.Context context) {
        super(context, new EndPortalGuardianModel(context.bakeLayer(EndPortalGuardianModel.LAYER_LOCATION)), 1.0F);
    }

    @Override
    public GuardianRenderState createRenderState() {
        return new GuardianRenderState();
    }

    @Override
    public void extractRenderState(EndPortalGuardianEntity entity, GuardianRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.attackTime = entity.getAttackAnim(partialTick);
        state.slamTicks = Math.max(0.0F, entity.getSlamTicks() - partialTick);
    }

    @Override
    public Identifier getTextureLocation(GuardianRenderState state) {
        return TEXTURE;
    }
}
