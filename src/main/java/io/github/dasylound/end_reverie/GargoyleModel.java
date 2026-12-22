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

/**
 * 石像鬼模型：同步自桌面 Blockbench「石像鬼1.bbmodel」（29 个 cube、128×128 UV）。
 * Blockbench 坐标系 (X右, Y上, Z前) 已按 Java Entity 规则转换为 Minecraft 实体模型坐标系
 * (X左, Y下, Z前)：坐标 (x,y,z)->(-x,-y,z)，旋转角 (rx,ry,rz)->(-rx,-ry,rz)，
 * 使模型正立、足底落在 y=0 与实体脚底/碰撞箱上下对齐（避免倒置与埋地）。
 * 贴图 {@code textures/entity/gargoyle.png}（石化时渲染器切 {@code gargoyle_stone.png}）。
 *
 * 肩胛骨、肩臂、翼根（含肩膀上方连接躯干的翼根组件）、三段翼膜与翼尖骨刺
 * 按左右分别归入 wing_l / wing_r 两个整组，绕共同肩胛轴整体运动；
 * 飞行时参考原版幻翼的余弦相位左右反相扑扇，白天石化时定格。
 * 根节点 scale_root 整体放大 1.5 倍，配合 1.8×3.0 碰撞箱。
 */
@OnlyIn(Dist.CLIENT)
public class GargoyleModel extends EntityModel<GargoyleRenderer.GargoyleRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "gargoyle"), "main");

    /** 双翼共同肩胛旋转轴（已转换到 Minecraft 模型坐标系，位于肩部翼根连接躯干处） */
    private static final float PIVOT_X = -4.0F;
    private static final float PIVOT_Y = -14.0F;
    private static final float PIVOT_Z = 5.0F;

    private final ModelPart wingLeft;
    private final ModelPart wingRight;

    public GargoyleModel(ModelPart root) {
        super(root);
        ModelPart scaleRoot = root.getChild("scale_root");
        this.wingLeft = scaleRoot.getChild("wing_l");
        this.wingRight = scaleRoot.getChild("wing_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // 1.21.11 LivingEntityRenderer 提交模型前执行 scale(-1,-1,1) 与 translate(0,-1.501,0)，
        // 即模型局部 y=+24（1.5 格）才对应实体脚底 y=0。scale_root 下移 24 模型单位后，
        // 1.5 倍缩放的足底经渲染管线变换恰好落在实体脚底/碰撞箱底面（不悬空、不埋地）。
        PartDefinition scaleRoot = partdefinition.addOrReplaceChild("scale_root", CubeListBuilder.create(),
            PartPose.offset(0.0F, 24.0F, 0.0F).withScale(1.5F));

        // 身体、头部、角、足爪等静态部件
        PartDefinition bb_main = scaleRoot.addOrReplaceChild("bb_main", CubeListBuilder.create(),
            PartPose.offset(0.0F, 0.0F, 0.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_00", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-11.0F, -12.0F, -1.0F, 12.0F, 12.0F, 12.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(2.0F, -9.0F, 0.0F, 0.0F, 0.0F, -0.48F));
        bb_main.addOrReplaceChild("gargoyle_cube_01", CubeListBuilder.create()
            .texOffs(0, 24).addBox(-9.0F, -10.0F, -1.0F, 10.0F, 10.0F, 10.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(5.0F, -14.0F, 1.0F, 0.0F, 0.0F, 0.48F));
        bb_main.addOrReplaceChild("gargoyle_cube_02", CubeListBuilder.create()
            .texOffs(20, 53).addBox(0.0F, -4.0F, -1.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(4.0F, -23.0F, 2.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_03", CubeListBuilder.create()
            .texOffs(20, 53).addBox(0.0F, -4.0F, -1.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(4.0F, -23.0F, 9.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_04", CubeListBuilder.create()
            .texOffs(50, 59).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(3.0F, -26.0F, 2.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_05", CubeListBuilder.create()
            .texOffs(50, 59).addBox(0.0F, -2.0F, -1.0F, 1.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(3.0F, -26.0F, 9.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_06", CubeListBuilder.create()
            .texOffs(40, 38).addBox(-2.0F, -4.0F, -1.0F, 3.0F, 4.0F, 10.0F, CubeDeformation.NONE),
            PartPose.offset(1.0F, -13.0F, 1.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_07", CubeListBuilder.create()
            .texOffs(40, 24).addBox(-5.0F, -6.0F, -1.0F, 6.0F, 6.0F, 8.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-11.0F, -6.0F, 2.0F, 0.0F, 0.0F, -0.3491F));
        bb_main.addOrReplaceChild("gargoyle_cube_14", CubeListBuilder.create()
            .texOffs(0, 59).addBox(-3.0F, -2.0F, -1.0F, 4.0F, 2.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offset(7.0F, 0.0F, -3.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_15", CubeListBuilder.create()
            .texOffs(0, 59).addBox(-3.0F, -2.0F, -1.0F, 4.0F, 2.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offset(6.0F, 0.0F, 12.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_18", CubeListBuilder.create()
            .texOffs(48, 20).addBox(-3.0F, -1.0F, -1.0F, 4.0F, 1.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offset(-18.0F, 0.0F, 11.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_19", CubeListBuilder.create()
            .texOffs(48, 20).addBox(-3.0F, -1.0F, -1.0F, 4.0F, 1.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offset(-18.0F, 0.0F, -2.0F));
        bb_main.addOrReplaceChild("gargoyle_cube_22", CubeListBuilder.create()
            .texOffs(14, 59).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 0.0F, 0.0F));

        // 两个整组翼：肩胛 + 肩臂 + 翼根 + 翼膜 + 翼尖，全部随组绕肩胛轴运动
        PartDefinition wingL = scaleRoot.addOrReplaceChild("wing_l", CubeListBuilder.create(),
            PartPose.offset(PIVOT_X, PIVOT_Y, PIVOT_Z));
        PartDefinition wingR = scaleRoot.addOrReplaceChild("wing_r", CubeListBuilder.create(),
            PartPose.offset(PIVOT_X, PIVOT_Y, PIVOT_Z));

        // ---------- +Z 侧（左翼）----------
        wingL.addOrReplaceChild("gargoyle_cube_08", CubeListBuilder.create()
            .texOffs(0, 44).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-12.0F, 2.0F, 5.0F, 0.0562F, 0.0668F, -2.4416F));
        wingL.addOrReplaceChild("gargoyle_cube_10", CubeListBuilder.create()
            .texOffs(48, 0).addBox(-5.0F, -9.0F, -1.0F, 6.0F, 9.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(6.0F, 10.0F, 7.0F, 0.0F, 0.0F, -0.2182F));
        wingL.addOrReplaceChild("gargoyle_cube_13", CubeListBuilder.create()
            .texOffs(24, 44).addBox(-3.0F, -5.0F, -1.0F, 4.0F, 5.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(5.0F, 9.0F, 7.0F, 0.0F, 0.0F, 2.1817F));
        wingL.addOrReplaceChild("gargoyle_cube_16", CubeListBuilder.create()
            .texOffs(48, 13).addBox(-8.0F, -4.0F, -1.0F, 9.0F, 4.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-10.0F, 11.0F, 6.0F, 0.0F, 0.0F, -0.2618F));
        wingL.addOrReplaceChild("gargoyle_cube_20", CubeListBuilder.create()
            .texOffs(0, 53).addBox(-7.0F, -4.0F, -1.0F, 8.0F, 4.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-1.0F, 2.0F, 7.0F));
        wingL.addOrReplaceChild("gargoyle_cube_23", CubeListBuilder.create()
            .texOffs(44, 52).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-7.0F, 2.0F, 9.0F, 0.0F, 0.0F, 0.5672F));
        wingL.addOrReplaceChild("gargoyle_cube_25", CubeListBuilder.create()
            .texOffs(24, 52).addBox(-8.0F, -10.0F, -1.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-10.0F, -9.0F, 10.0F, 0.0F, 0.0F, -2.0508F));
        wingL.addOrReplaceChild("gargoyle_cube_28", CubeListBuilder.create()
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-20.0F, -2.0F, 10.0F, 0.0F, 0.0F, 0.5236F));

        // ---------- -Z 侧（右翼）----------
        wingR.addOrReplaceChild("gargoyle_cube_09", CubeListBuilder.create()
            .texOffs(0, 44).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-12.0F, 3.0F, -6.0F, 0.0562F, 0.0668F, -2.4416F));
        wingR.addOrReplaceChild("gargoyle_cube_11", CubeListBuilder.create()
            .texOffs(48, 0).addBox(-5.0F, -9.0F, -1.0F, 6.0F, 9.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(6.0F, 10.0F, -9.0F, 0.0F, 0.0F, -0.2182F));
        wingR.addOrReplaceChild("gargoyle_cube_12", CubeListBuilder.create()
            .texOffs(24, 44).addBox(-3.0F, -5.0F, -1.0F, 4.0F, 5.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(5.0F, 9.0F, -8.0F, 0.0F, 0.0F, 2.1817F));
        wingR.addOrReplaceChild("gargoyle_cube_17", CubeListBuilder.create()
            .texOffs(48, 13).addBox(-8.0F, -4.0F, -1.0F, 9.0F, 4.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-10.0F, 11.0F, -7.0F, 0.0F, 0.0F, -0.2618F));
        wingR.addOrReplaceChild("gargoyle_cube_21", CubeListBuilder.create()
            .texOffs(0, 53).addBox(-7.0F, -4.0F, -1.0F, 8.0F, 4.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-1.0F, 2.0F, -7.0F));
        wingR.addOrReplaceChild("gargoyle_cube_24", CubeListBuilder.create()
            .texOffs(44, 52).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-7.0F, 2.0F, -8.0F, 0.0F, 0.0F, 0.5672F));
        wingR.addOrReplaceChild("gargoyle_cube_26", CubeListBuilder.create()
            .texOffs(24, 52).addBox(-8.0F, -10.0F, -1.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-10.0F, -9.0F, -9.0F, 0.0F, 0.0F, -2.0508F));
        wingR.addOrReplaceChild("gargoyle_cube_27", CubeListBuilder.create()
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-20.0F, -2.0F, -9.0F, 0.0F, 0.0F, 0.5236F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(GargoyleRenderer.GargoyleRenderState state) {
        super.setupAnim(state);
        // 参照幻翼：cos 相位（约 0.13 rad/tick，周期约 48 tick）、±20° 幅度，
        // 左右肩胛翼组（含翼根组件）绕 X 轴反相上下扑扇；
        // MC 模型坐标系 +Y 向下，故 +Z 侧翼组 xRot 取正时向上抬起；
        // 入夜螺旋升空时加快周期并加大幅度，白天石化时定格
        float flap;
        if (state.petrified) {
            flap = 0.0F;
        } else if (state.ascending) {
            flap = Mth.cos(state.flapPhase * 0.22F) * 0.58F;
        } else {
            flap = Mth.cos(state.flapPhase * 0.13F) * 0.35F;
        }
        this.wingLeft.xRot = flap;
        this.wingRight.xRot = -flap;
    }
}
