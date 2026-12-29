package io.github.dasylound.end_reverie;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.resources.Identifier;

/** 末影仆从 / 末影狂暴仆从渲染器：原版末影人骨架 + 身体贴图 + 蓝色发光眼层。 */
public class EndermanServantRenderer extends
    MobRenderer<EndermanServantEntity, EndermanRenderState, EndermanModel<EndermanRenderState>> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/servant_enderman.png");

    public EndermanServantRenderer(EntityRendererProvider.Context context) {
        super(context, new EndermanModel<>(context.bakeLayer(ModelLayers.ENDERMAN)), 0.5F);
        this.addLayer(new EndermanServantEyesLayer(this));
    }

    @Override
    public Identifier getTextureLocation(EndermanRenderState state) {
        return TEXTURE;
    }

    @Override
    public EndermanRenderState createRenderState() {
        return new EndermanRenderState();
    }

    @Override
    public void extractRenderState(EndermanServantEntity entity, EndermanRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTick, this.itemModelResolver);
    }
}
