package io.github.dasylound.end_reverie;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

/**
 * 项链饰品模型：贴在人物身体上的颈环 + 两条 V 形垂链 + 胸前菱形吊坠（金框红宝石）。
 *
 * <p>骨架与 {@link HumanoidModel} 一致（head/hat/body/arms/legs），项链挂在 body 骨骼下，
 * 因此与主体共用同一份 {@link AvatarRenderState} 动画：行走摆臂、潜行前倾、游泳、鞘翅俯冲时都会跟着胸口移动。
 * 贴图为独立图集 {@code textures/entity/accessory/necklace_calamity.png}（32×32）：
 * UV 区域 (0,0) 链条、(0,10) 金质吊坠、(20,0) 红宝石。
 */
public class NecklaceAccessoryModel extends HumanoidModel<AvatarRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "accessory_necklace"), "main");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        EndReverie.MODID, "textures/entity/accessory/necklace_calamity.png");

    public NecklaceAccessoryModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);

        // 身体：颈环（前后左右四段）+ 两条斜向垂链 + 吊坠组（顶/底板/左右/底尖）+ 中央宝石
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            // ---- 颈环：贴在身体最上沿一圈（UV 区 0,0）----
            .texOffs(0, 0).addBox(-4.0F, 0.2F, -2.55F, 8.0F, 1.0F, 0.5F)   // 正前
            .texOffs(0, 0).addBox(-4.0F, 0.2F, 2.05F, 8.0F, 1.0F, 0.5F)    // 正后
            .texOffs(0, 0).addBox(4.05F, 0.2F, -2.05F, 0.5F, 1.0F, 4.1F)   // 左侧
            .texOffs(0, 0).addBox(-4.55F, 0.2F, -2.05F, 0.5F, 1.0F, 4.1F)  // 右侧
            // ---- 吊坠：菱形金板，中心在胸口 (0, 6.4) ----
            .texOffs(0, 10).addBox(-1.0F, 3.5F, -2.95F, 2.0F, 1.2F, 0.7F)  // 顶尖
            .texOffs(0, 10).addBox(-2.0F, 4.4F, -2.95F, 4.0F, 4.0F, 0.7F)  // 主板
            .texOffs(0, 10).addBox(-3.0F, 5.4F, -2.95F, 1.0F, 2.0F, 0.7F)  // 左尖
            .texOffs(0, 10).addBox(2.0F, 5.4F, -2.95F, 1.0F, 2.0F, 0.7F)   // 右尖
            .texOffs(0, 10).addBox(-1.0F, 8.4F, -2.95F, 2.0F, 1.2F, 0.7F)  // 底尖
            // ---- 中央宝石：凸出吊坠表面（UV 区 20,0）----
            .texOffs(20, 0).addBox(-1.0F, 5.4F, -3.35F, 2.0F, 2.0F, 0.5F),
            PartPose.offset(0.0F, 0.0F, 0.0F));

        // 两条 V 形垂链：挂在颈环两侧，向胸口中心斜下方收拢（绕 Z 轴倾斜）
        body.addOrReplaceChild("chain_left",
            CubeListBuilder.create().texOffs(0, 0).addBox(-0.5F, 0.0F, -0.3F, 1.0F, 4.0F, 0.6F),
            PartPose.offsetAndRotation(3.1F, 0.9F, -2.45F, 0.0F, 0.0F, 0.62F));
        body.addOrReplaceChild("chain_right",
            CubeListBuilder.create().texOffs(0, 0).addBox(-0.5F, 0.0F, -0.3F, 1.0F, 4.0F, 0.6F),
            PartPose.offsetAndRotation(-3.1F, 0.9F, -2.45F, 0.0F, 0.0F, -0.62F));

        root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 32, 32);
    }
}
