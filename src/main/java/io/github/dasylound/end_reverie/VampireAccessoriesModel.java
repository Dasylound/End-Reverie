package io.github.dasylound.end_reverie;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

/**
 * 高级吸血鬼独立配饰模型（披风挂在 body 背后，法杖握在 right_arm）。
 * 骨架层级与 {@link HumanoidModel} 完全一致，故 setupAnim(state) 会自动
 * 与主体人形骨架同步动画（走路摆臂、蓄力抬手、挥击等）。
 * 贴图为独立 atlas {@code textures/entity/cape_accessories.png}，
 * 不占用主体 advanced_vampire.png，方便后续替换主体贴图。
 */
public class VampireAccessoriesModel extends HumanoidModel<HumanoidRenderState> {

    public static final ModelLayerLocation CAPE_LAYER =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "vampire_accessories"), "cape");
    public static final ModelLayerLocation STAFF_LAYER =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "vampire_accessories"), "staff");

    public static final Identifier TEXTURE_CAPE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/cape_accessories.png");
    public static final Identifier TEXTURE_STAFF =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/staff_accessories.png");

    /** 披风模型：挂在 body 骨骼下（背后 +Z 侧） */
    public static class Cape extends HumanoidModel<HumanoidRenderState> {
        public Cape(ModelPart root) { super(root); }

        public static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));
            head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
            // 披风紧贴背部（z=2.1，身体背面 z=2.0，留 0.1 防共面），保留下移 1.5
            root.addOrReplaceChild("body",
        CubeListBuilder.create()
            .texOffs(0, 0).addBox(-6.00F, 2.50F, 2.10F, 2.00F, 2.00F, 1.00F)
            .texOffs(6, 0).addBox(-4.00F, 2.50F, 2.10F, 2.00F, 4.00F, 1.00F)
            .texOffs(12, 0).addBox(-2.00F, 2.50F, 2.10F, 2.00F, 2.00F, 1.00F)
            .texOffs(18, 0).addBox(0.00F, 2.50F, 2.10F, 2.00F, 2.00F, 1.00F)
            .texOffs(24, 0).addBox(2.00F, 2.50F, 2.10F, 2.00F, 2.00F, 1.00F)
            .texOffs(30, 0).addBox(4.00F, 1.50F, 2.10F, 2.00F, 2.00F, 1.00F)
            .texOffs(36, 0).addBox(-6.00F, 4.50F, 2.10F, 2.00F, 2.00F, 1.00F)
            .texOffs(42, 0).addBox(-6.00F, 6.50F, 2.10F, 2.00F, 5.00F, 1.00F)
            .texOffs(48, 0).addBox(-4.00F, 6.50F, 2.10F, 2.00F, 6.00F, 1.00F)
            .texOffs(54, 0).addBox(-2.00F, 4.50F, 2.10F, 2.00F, 10.00F, 1.00F)
            .texOffs(60, 0).addBox(0.00F, 4.50F, 2.10F, 2.00F, 7.00F, 1.00F)
            .texOffs(66, 0).addBox(2.00F, 4.50F, 2.10F, 2.00F, 8.00F, 1.00F)
            .texOffs(72, 0).addBox(4.00F, 3.50F, 2.10F, 2.00F, 2.00F, 1.00F)
                , PartPose.offset(0.0F, 0.0F, 0.0F));
            root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12.0F, 0.0F));
            root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12.0F, 0.0F));
            return LayerDefinition.create(mesh, 128, 128);
        }
    }

    /** 法杖模型：握在 right_arm 骨骼下 */
    public static class Staff extends HumanoidModel<HumanoidRenderState> {
        public Staff(ModelPart root) { super(root); }

        public static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));
            head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
            root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));
            // 手杖挂在 right_arm 下的子骨骼 staff_pivot：
            // 手握柄中部（几何沿局部 Y 下移 6，使原点落在握持处），绕 X 轴 +2.0 rad（约 115°），
            // 使局部 -Y 端的金色杖头朝吸血鬼前方（-Z）并略向上抬起约 25°，长柄向后下方伸出；
            // 绕 Z 轴微倾 -0.20 rad 保持外侧斜度。
            root.addOrReplaceChild("right_arm",
                CubeListBuilder.create(),
                PartPose.offset(-5.0F, 2.0F, 0.0F))
                .addOrReplaceChild("staff_pivot",
        CubeListBuilder.create()
            .texOffs(0, 0).addBox(-0.75F, -7.00F, -0.75F, 1.50F, 13.50F, 1.50F)
            .texOffs(6, 0).addBox(0.00F, -8.50F, -0.38F, 0.75F, 3.00F, 2.25F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, -2.0F, 2.0F, 0.0F, -0.20F));
            root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12.0F, 0.0F));
            root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12.0F, 0.0F));
            return LayerDefinition.create(mesh, 128, 128);
        }
    }

    public VampireAccessoriesModel(ModelPart root) { super(root); }
}
