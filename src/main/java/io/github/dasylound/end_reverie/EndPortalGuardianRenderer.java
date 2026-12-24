package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 末影守门人渲染器：Blockbench 贴图 #9 导出为 end_portal_guardian.png。 */
@OnlyIn(Dist.CLIENT)
public class EndPortalGuardianRenderer extends MobRenderer<EndPortalGuardianEntity, LivingEntityRenderState, EndPortalGuardianModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/end_portal_guardian.png");

    public EndPortalGuardianRenderer(EntityRendererProvider.Context context) {
        super(context, new EndPortalGuardianModel(context.bakeLayer(EndPortalGuardianModel.LAYER_LOCATION)), 1.0F);
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return TEXTURE;
    }
}
