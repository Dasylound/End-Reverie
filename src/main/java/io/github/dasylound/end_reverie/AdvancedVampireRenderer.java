package io.github.dasylound.end_reverie;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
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

    /**
     * 经典 64x64 独立 UV 布局：左右手臂/左右腿各占独立贴图区域，
     * 以保留用户模型的左右差异（如一只手臂绿宝石、另一只粉色条纹）。
     * 骨骼名、box 尺寸、PartPose 偏移与原版 HumanoidModel.createMesh 完全一致，
     * 因此动画与配饰层同步不受影响；仅 UV 分配改为经典不镜像布局。
     */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("hat",
            CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, CubeDeformation.NONE.extend(0.5F)),
            PartPose.ZERO);
        root.addOrReplaceChild("body",
            CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 0.0F, 0.0F));
        root.addOrReplaceChild("right_arm",
            CubeListBuilder.create().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm",
            CubeListBuilder.create().texOffs(32, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg",
            CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg",
            CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offset(1.9F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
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
