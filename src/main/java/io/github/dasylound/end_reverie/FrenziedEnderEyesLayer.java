package io.github.dasylound.end_reverie;

import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** 狂暴末影人红色发光眼层：形状/UV 与原版眼睛层一致，仅换红色贴图。 */
public class FrenziedEnderEyesLayer extends EyesLayer<EndermanRenderState, EndermanModel<EndermanRenderState>> {

    private static final RenderType FRENZIED_EYES = RenderTypes.eyes(
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/frenzied_enderman_eyes.png"));

    public FrenziedEnderEyesLayer(RenderLayerParent<EndermanRenderState, EndermanModel<EndermanRenderState>> parent) {
        super(parent);
    }

    @Override
    public RenderType renderType() {
        return FRENZIED_EYES;
    }
}
