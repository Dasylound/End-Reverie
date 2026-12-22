package io.github.dasylound.end_reverie;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

/**
 * 狼人渲染器（占位）：当前复用标准人形网格与临时贴图，便于先测试实体数值与攻击逻辑；
 * 待用户完成狼人 bbmodel 后替换为独立模型与贴图，并由 {@link WerewolfEntity#getBiteOpen(float)}
 * 驱动张嘴撕咬的下颌动画。
 */
public class WerewolfRenderer extends HumanoidMobRenderer<WerewolfEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "werewolf"), "main");

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/werewolf.png");

    public WerewolfRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(LAYER_LOCATION)), 0.5F);
    }

    public static LayerDefinition createBodyLayer() {
        return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 64);
    }

    @Override
    public HumanoidRenderState createRenderState() {
        return new HumanoidRenderState();
    }

    @Override
    public Identifier getTextureLocation(HumanoidRenderState state) {
        return TEXTURE;
    }
}
