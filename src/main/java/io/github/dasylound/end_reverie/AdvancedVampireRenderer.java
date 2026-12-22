package io.github.dasylound.end_reverie;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

/**
 * 高级吸血鬼渲染器：复用原版人形骨架网格（头/身/手/腿），
 * 贴图 {@code textures/entity/advanced_vampire.png}（用户自绘，先沿用下级占位）。
 *
 * 配饰层预留：用户后续在 Blockbench 制作独立配饰（披风/王冠/手杖等）后，
 * 在此注册独立 ModelLayerLocation 并通过 {@code addRenderLayer} 叠加到骨架上，
 * 与旧人形骨架组合，不改动主体网格。
 */
public class AdvancedVampireRenderer extends HumanoidMobRenderer<AdvancedVampireEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "advanced_vampire"), "main");

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/advanced_vampire.png");

    public AdvancedVampireRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(LAYER_LOCATION)), 0.5F);
        this.addLayer(new VampireAccessoriesLayer(this, context.getModelSet()));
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

    /** 蓄力魔法球时主手抬起（CROSSBOW_CHARGE），其余时间不举手 */
    @Override
    protected HumanoidModel.ArmPose getArmPose(AdvancedVampireEntity entity, HumanoidArm arm) {
        if (entity.isCharging() && arm == HumanoidArm.RIGHT) {
            return HumanoidModel.ArmPose.CROSSBOW_CHARGE;
        }
        return HumanoidModel.ArmPose.EMPTY;
    }
}
