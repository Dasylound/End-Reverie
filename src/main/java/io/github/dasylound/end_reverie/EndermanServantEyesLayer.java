package io.github.dasylound.end_reverie;

import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** 末影仆从蓝色发光眼层：形状/UV 与原版眼睛层一致，仅换蓝眼贴图。 */
public class EndermanServantEyesLayer extends EyesLayer<EndermanRenderState, EndermanModel<EndermanRenderState>> {

    private static final RenderType SERVANT_EYES = RenderTypes.eyes(
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/servant_enderman_eyes.png"));

    public EndermanServantEyesLayer(
        RenderLayerParent<EndermanRenderState, EndermanModel<EndermanRenderState>> parent) {
        super(parent);
    }

    @Override
    public RenderType renderType() {
        return SERVANT_EYES;
    }
}
