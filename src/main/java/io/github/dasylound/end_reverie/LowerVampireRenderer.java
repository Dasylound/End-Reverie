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
 * 下级吸血鬼渲染器：复用原版人形骨架网格（头/身/手/腿），
 * 使用用户自绘贴图 end_reverie:textures/entity/lower_vampire.png。
 */
public class LowerVampireRenderer extends HumanoidMobRenderer<LowerVampireEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {

    /** 模型层位置，客户端注册时用 */
    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "lower_vampire"), "main");

    /** 贴图路径 */
    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/lower_vampire.png");

    public LowerVampireRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(LAYER_LOCATION)), 0.5F);
    }

    /** 构建模型网格：标准人形（64×64 贴图布局，含 hat 外层） */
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

    /** 供 HumanoidMobRenderer 判断手臂姿势（普通行走，不举手） */
    @Override
    protected HumanoidModel.ArmPose getArmPose(LowerVampireEntity entity, net.minecraft.world.entity.HumanoidArm arm) {
        return HumanoidModel.ArmPose.EMPTY;
    }
}
