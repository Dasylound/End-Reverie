package io.github.dasylound.end_reverie;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * 石像鬼模型：照搬 Blockbench「模组版实体」导出（石像鬼1.java）的 29 个 cube 几何与 128×128 UV，
 * 贴图 {@code textures/entity/gargoyle.png}（石化时渲染器切 {@code gargoyle_stone.png}）。
 *
 * 为支持飞行扑扇，把原导出中左右合并在同一 cube_rN 的翼膜拆成左右两个独立 ModelPart，
 * 加上本来独立的 cube_r7 / cube_r8，共 10 个翼膜部件；其余身体/头/角/爪部件保持原固定姿态。
 * 夜间飞行时两翼绕 X 轴同步上下扑扇，白天石化（petrified）时定格。
 * 根节点 scale_root 以实体脚底为轴心整体放大 1.5 倍，配合 1.8×3.0 碰撞箱。
 */
@OnlyIn(Dist.CLIENT)
public class GargoyleModel extends EntityModel<GargoyleRenderer.GargoyleRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "gargoyle"), "main");

    private final ModelPart bb_main;
    private final List<ModelPart> wings = new ArrayList<>();
    private final List<Float> wingBaseXRot = new ArrayList<>();

    public GargoyleModel(ModelPart root) {
        super(root);
        // scale_root 以实体脚底（模型原点）为轴心整体放大 1.5 倍，与 1.8×3.0 碰撞箱匹配
        this.bb_main = root.getChild("scale_root").getChild("bb_main");
        for (String name : new String[] {
            "wing_r1_l", "wing_r1_r", "wing_r2_l", "wing_r2_r",
            "wing_r3_l", "wing_r3_r", "wing_r4_l", "wing_r4_r",
            "cube_r7", "cube_r8"
        }) {
            ModelPart part = this.bb_main.getChild(name);
            this.wings.add(part);
            this.wingBaseXRot.add(part.xRot);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition scaleRoot = partdefinition.addOrReplaceChild("scale_root", CubeListBuilder.create(),
            PartPose.offset(0.0F, 0.0F, 0.0F).withScale(1.5F));

        PartDefinition bb_main = scaleRoot.addOrReplaceChild("bb_main", CubeListBuilder.create()
            .texOffs(20, 53).addBox(4.0F, -27.0F, 1.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(20, 53).addBox(4.0F, -27.0F, 8.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(50, 59).addBox(3.0F, -28.0F, 1.0F, 1.0F, 2.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(50, 59).addBox(3.0F, -28.0F, 8.0F, 1.0F, 2.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(40, 38).addBox(-1.0F, -15.0F, 0.0F, 3.0F, 4.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(0, 59).addBox(4.0F, 3.0F, -4.0F, 4.0F, 2.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(0, 59).addBox(3.0F, 3.0F, 11.0F, 4.0F, 2.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(48, 20).addBox(-18.0F, 5.0F, 10.0F, 4.0F, 1.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(48, 20).addBox(-18.0F, 5.0F, -3.0F, 4.0F, 1.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(0, 53).addBox(-12.0F, -16.0F, 11.0F, 8.0F, 4.0F, 2.0F, CubeDeformation.NONE)
            .texOffs(0, 53).addBox(-12.0F, -16.0F, -3.0F, 8.0F, 4.0F, 2.0F, CubeDeformation.NONE)
            .texOffs(14, 59).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 24.0F, 0.0F));

        // cube_r1 左右拆分（翼尖小骨刺）
        bb_main.addOrReplaceChild("wing_r1_l", CubeListBuilder.create()
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-24.0F, -16.0F, 15.0F, 0.0F, 0.0F, 0.5236F));
        bb_main.addOrReplaceChild("wing_r1_r", CubeListBuilder.create()
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -20.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-24.0F, -16.0F, 15.0F, 0.0F, 0.0F, 0.5236F));

        // cube_r2 左右拆分（上翼膜 9×10×1）
        bb_main.addOrReplaceChild("wing_r2_l", CubeListBuilder.create()
            .texOffs(24, 52).addBox(-8.0F, -10.0F, -1.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-14.0F, -23.0F, -4.0F, 0.0F, 0.0F, -2.0508F));
        bb_main.addOrReplaceChild("wing_r2_r", CubeListBuilder.create()
            .texOffs(24, 52).addBox(-8.0F, -10.0F, 18.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-14.0F, -23.0F, -4.0F, 0.0F, 0.0F, -2.0508F));

        // cube_r3 左右拆分（中翼膜 9×6×1）
        bb_main.addOrReplaceChild("wing_r3_l", CubeListBuilder.create()
            .texOffs(44, 52).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-11.0F, -12.0F, -3.0F, 0.0F, 0.0F, 0.5672F));
        bb_main.addOrReplaceChild("wing_r3_r", CubeListBuilder.create()
            .texOffs(44, 52).addBox(-8.0F, -6.0F, 16.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-11.0F, -12.0F, -3.0F, 0.0F, 0.0F, 0.5672F));

        // cube_r4 左右拆分（下翼膜 9×4×3）
        bb_main.addOrReplaceChild("wing_r4_l", CubeListBuilder.create()
            .texOffs(48, 13).addBox(-8.0F, -4.0F, -1.0F, 9.0F, 4.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-11.0F, 4.0F, -2.0F, 0.0F, 0.0F, -0.2618F));
        bb_main.addOrReplaceChild("wing_r4_r", CubeListBuilder.create()
            .texOffs(48, 13).addBox(-8.0F, -4.0F, 12.0F, 9.0F, 4.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-11.0F, 4.0F, -2.0F, 0.0F, 0.0F, -0.2618F));

        bb_main.addOrReplaceChild("cube_r5", CubeListBuilder.create()
            .texOffs(24, 44).addBox(-3.0F, -5.0F, -1.0F, 4.0F, 5.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(24, 44).addBox(-3.0F, -5.0F, -16.0F, 4.0F, 5.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, 0.0F, 12.0F, 0.0F, 0.0F, 2.1817F));

        bb_main.addOrReplaceChild("cube_r6", CubeListBuilder.create()
            .texOffs(48, 0).addBox(-5.0F, -9.0F, -1.0F, 6.0F, 9.0F, 4.0F, CubeDeformation.NONE)
            .texOffs(48, 0).addBox(-5.0F, -9.0F, 15.0F, 6.0F, 9.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(2.0F, 0.0F, -4.0F, 0.0F, 0.0F, -0.2182F));

        // cube_r7 / cube_r8 本就是左右独立翼根部件
        bb_main.addOrReplaceChild("cube_r7", CubeListBuilder.create()
            .texOffs(0, 44).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-13.0F, -6.0F, -1.0F, 0.0562F, 0.0668F, -2.4416F));

        bb_main.addOrReplaceChild("cube_r8", CubeListBuilder.create()
            .texOffs(0, 44).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-14.0F, -6.0F, 10.0F, 0.0562F, 0.0668F, -2.4416F));

        bb_main.addOrReplaceChild("cube_r9", CubeListBuilder.create()
            .texOffs(40, 24).addBox(-5.0F, -6.0F, -1.0F, 6.0F, 6.0F, 8.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-10.0F, -2.0F, 2.0F, 0.0F, 0.0F, -0.3491F));

        bb_main.addOrReplaceChild("cube_r10", CubeListBuilder.create()
            .texOffs(0, 24).addBox(-9.0F, -10.0F, -1.0F, 10.0F, 10.0F, 10.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(5.0F, -12.0F, 1.0F, 0.0F, 0.0F, 0.48F));

        bb_main.addOrReplaceChild("cube_r11", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-11.0F, -12.0F, -1.0F, 12.0F, 12.0F, 12.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(2.0F, -5.0F, 0.0F, 0.0F, 0.0F, -0.48F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(GargoyleRenderer.GargoyleRenderState state) {
        // 白天石化定格；夜间飞行时左右翼同步上下扑扇（绕 X 轴，周期约 18 tick，幅度约 18°）
        float flap = state.petrified ? 0.0F : Mth.sin(state.flapPhase * 0.35F) * 0.32F;
        for (int i = 0; i < this.wings.size(); i++) {
            this.wings.get(i).xRot = this.wingBaseXRot.get(i) + flap;
        }
    }
}
