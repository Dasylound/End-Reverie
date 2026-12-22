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
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 石像鬼模型：照搬 Blockbench「模组版实体」导出（石像鬼1.java）的 29 个 cube 几何与 128×128 UV，
 * 贴图 {@code textures/entity/gargoyle.png}（石化时渲染器切 {@code gargoyle_stone.png}）。
 * 模型为单根 bb_main + 11 个带旋转的 cube_rN 子部件，无独立骨骼动画，
 * 白天石化与夜间飞行均保持这套固定姿态，靠实体移动/转向体现飞行。
 */
@OnlyIn(Dist.CLIENT)
public class GargoyleModel extends EntityModel<LivingEntityRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "gargoyle"), "main");

    private final ModelPart bb_main;

    public GargoyleModel(ModelPart root) {
        super(root);
        this.bb_main = root.getChild("bb_main");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition bb_main = partdefinition.addOrReplaceChild("bb_main", CubeListBuilder.create()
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

        bb_main.addOrReplaceChild("cube_r1", CubeListBuilder.create()
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -20.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-24.0F, -16.0F, 15.0F, 0.0F, 0.0F, 0.5236F));

        bb_main.addOrReplaceChild("cube_r2", CubeListBuilder.create()
            .texOffs(24, 52).addBox(-8.0F, -10.0F, -1.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(24, 52).addBox(-8.0F, -10.0F, 18.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-14.0F, -23.0F, -4.0F, 0.0F, 0.0F, -2.0508F));

        bb_main.addOrReplaceChild("cube_r3", CubeListBuilder.create()
            .texOffs(44, 52).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(44, 52).addBox(-8.0F, -6.0F, 16.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-11.0F, -12.0F, -3.0F, 0.0F, 0.0F, 0.5672F));

        bb_main.addOrReplaceChild("cube_r4", CubeListBuilder.create()
            .texOffs(48, 13).addBox(-8.0F, -4.0F, -1.0F, 9.0F, 4.0F, 3.0F, CubeDeformation.NONE)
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
    public void setupAnim(LivingEntityRenderState state) {
        // 固定姿态模型：白天石化与夜间飞行共用，无骨骼动画
    }
}
