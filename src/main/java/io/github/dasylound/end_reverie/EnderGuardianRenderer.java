package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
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
    }

    @Override
    public Identifier getTextureLocation(EnderGuardianRenderState state) {
        return TEXTURE;
    }
}
