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
 * 石像鬼模型：照搬 Blockbench「模组版实体」导出（石像鬼1.java）的 29 个 cube 几何与 128×128 UV，
 * 贴图 {@code textures/entity/gargoyle.png}（石化时渲染器切 {@code gargoyle_stone.png}）。
 *
 * 肩胛骨（cube_r5）、肩臂（cube_r6）、翼根（cube_r7/r8）、三段翼膜（cube_r2/r3/r4）与翼尖骨刺（cube_r1）
 * 按左右分别归入 wing_l / wing_r 两个整组，绕共同肩胛轴整体运动；飞行时参考原版幻翼的余弦相位
 * 左右反相扑扇，白天石化时定格。
 * 根节点 scale_root 以实体脚底为轴心整体放大 1.5 倍，配合 1.8×3.0 碰撞箱。
 */
@OnlyIn(Dist.CLIENT)
public class GargoyleModel extends EntityModel<GargoyleRenderer.GargoyleRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "gargoyle"), "main");

    /** 双翼共同肩胛旋转轴（模型原始单位，与 bb_main 的 y=24 同一坐标系；左右对称轴为 z=5） */
    private static final float PIVOT_X = -5.0F;
    private static final float PIVOT_Y = 22.0F;
    private static final float PIVOT_Z = 5.0F;

    private final ModelPart wingLeft;
    private final ModelPart wingRight;

    public GargoyleModel(ModelPart root) {
        super(root);
        ModelPart scaleRoot = root.getChild("scale_root");
        this.wingLeft = scaleRoot.getChild("wing_l");
        this.wingRight = scaleRoot.getChild("wing_r");
    }

    /** 把原 bb_main 坐标系下的部件挂入肩胛翼组，保持初始姿态完全不变 */
    private static void addWingPart(PartDefinition group, String name, CubeListBuilder builder,
                                    float x, float y, float z, float xRot, float yRot, float zRot) {
        group.addOrReplaceChild(name, builder,
            PartPose.offsetAndRotation(x - PIVOT_X, 24.0F + y - PIVOT_Y, z - PIVOT_Z, xRot, yRot, zRot));
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // 模型原始导出以 y=24 为脚底、向下为正（脚底在实体原点下方约 2.8125 格，1.5 倍后）。
        // scale_root 上移 -45.0 模型单位（-2.8125 格）再放大 1.5 倍，使脚底对齐实体原点 y=0，
        // 与 1.8×3.0 碰撞箱（原点向上 3 格）上下重合，足部不再埋进地面。
        PartDefinition scaleRoot = partdefinition.addOrReplaceChild("scale_root", CubeListBuilder.create(),
            PartPose.offset(0.0F, -45.0F, 0.0F).withScale(1.5F));

        // 身体、头部、角、足爪等静态部件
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
            .texOffs(14, 59).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 24.0F, 0.0F));

        bb_main.addOrReplaceChild("cube_r9", CubeListBuilder.create()
            .texOffs(40, 24).addBox(-5.0F, -6.0F, -1.0F, 6.0F, 6.0F, 8.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-10.0F, -2.0F, 2.0F, 0.0F, 0.0F, -0.3491F));

        // 躯干（cube_r10）与头部（cube_r11）保持静态，随 bb_main 一起放大
        bb_main.addOrReplaceChild("cube_r10", CubeListBuilder.create()
            .texOffs(0, 24).addBox(-9.0F, -10.0F, -1.0F, 10.0F, 10.0F, 10.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(5.0F, -12.0F, 1.0F, 0.0F, 0.0F, 0.48F));

        bb_main.addOrReplaceChild("cube_r11", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-11.0F, -12.0F, -1.0F, 12.0F, 12.0F, 12.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(2.0F, -5.0F, 0.0F, 0.0F, 0.0F, -0.48F));

        // 两个整组翼：肩胛 + 肩臂 + 翼根 + 翼膜 + 翼尖，全部随组一起绕 PIVOT 转动
        PartDefinition wingL = scaleRoot.addOrReplaceChild("wing_l", CubeListBuilder.create(),
            PartPose.offset(PIVOT_X, PIVOT_Y, PIVOT_Z));
        PartDefinition wingR = scaleRoot.addOrReplaceChild("wing_r", CubeListBuilder.create(),
            PartPose.offset(PIVOT_X, PIVOT_Y, PIVOT_Z));

        // ---------- +Z 侧（左翼）----------
        // 肩膀上方连接躯干与翅膀的翼根组件（原 bb_main 中 texOffs(0,53) 的 +Z 侧 cube）
        wingL.addOrReplaceChild("wing_l_shoulder", CubeListBuilder.create()
            .texOffs(0, 53).addBox(-12.0F, -16.0F, 11.0F, 8.0F, 4.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-PIVOT_X, 24.0F - PIVOT_Y, -PIVOT_Z));
        // 肩胛骨 cube_r5 的 +Z 半片
        addWingPart(wingL, "wing_l_r5", CubeListBuilder.create()
            .texOffs(24, 44).addBox(-3.0F, -5.0F, -1.0F, 4.0F, 5.0F, 3.0F, CubeDeformation.NONE),
            0.0F, 0.0F, 12.0F, 0.0F, 0.0F, 2.1817F);
        // 肩臂 cube_r6 的 +Z 半片
        addWingPart(wingL, "wing_l_r6", CubeListBuilder.create()
            .texOffs(48, 0).addBox(-5.0F, -9.0F, 15.0F, 6.0F, 9.0F, 4.0F, CubeDeformation.NONE),
            2.0F, 0.0F, -4.0F, 0.0F, 0.0F, -0.2182F);
        // 翼根 cube_r8
        addWingPart(wingL, "wing_l_r8", CubeListBuilder.create()
            .texOffs(0, 44).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            -14.0F, -6.0F, 10.0F, 0.0562F, 0.0668F, -2.4416F);
        // 上翼膜 cube_r2 的 +Z 半片
        addWingPart(wingL, "wing_l_r2", CubeListBuilder.create()
            .texOffs(24, 52).addBox(-8.0F, -10.0F, 18.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE),
            -14.0F, -23.0F, -4.0F, 0.0F, 0.0F, -2.0508F);
        // 中翼膜 cube_r3 的 +Z 半片
        addWingPart(wingL, "wing_l_r3", CubeListBuilder.create()
            .texOffs(44, 52).addBox(-8.0F, -6.0F, 16.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE),
            -11.0F, -12.0F, -3.0F, 0.0F, 0.0F, 0.5672F);
        // 下翼膜 cube_r4 的 +Z 半片
        addWingPart(wingL, "wing_l_r4", CubeListBuilder.create()
            .texOffs(48, 13).addBox(-8.0F, -4.0F, 12.0F, 9.0F, 4.0F, 3.0F, CubeDeformation.NONE),
            -11.0F, 4.0F, -2.0F, 0.0F, 0.0F, -0.2618F);
        // 翼尖骨刺 cube_r1 的 +Z 半片
        addWingPart(wingL, "wing_l_r1", CubeListBuilder.create()
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            -24.0F, -16.0F, 15.0F, 0.0F, 0.0F, 0.5236F);

        // ---------- -Z 侧（右翼）----------
        // 肩膀上方连接躯干与翅膀的翼根组件（原 bb_main 中 texOffs(0,53) 的 -Z 侧 cube）
        wingR.addOrReplaceChild("wing_r_shoulder", CubeListBuilder.create()
            .texOffs(0, 53).addBox(-12.0F, -16.0F, -3.0F, 8.0F, 4.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-PIVOT_X, 24.0F - PIVOT_Y, -PIVOT_Z));
        // 肩胛骨 cube_r5 的 -Z 半片
        addWingPart(wingR, "wing_r_r5", CubeListBuilder.create()
            .texOffs(24, 44).addBox(-3.0F, -5.0F, -16.0F, 4.0F, 5.0F, 3.0F, CubeDeformation.NONE),
            0.0F, 0.0F, 12.0F, 0.0F, 0.0F, 2.1817F);
        // 肩臂 cube_r6 的 -Z 半片
        addWingPart(wingR, "wing_r_r6", CubeListBuilder.create()
            .texOffs(48, 0).addBox(-5.0F, -9.0F, -1.0F, 6.0F, 9.0F, 4.0F, CubeDeformation.NONE),
            2.0F, 0.0F, -4.0F, 0.0F, 0.0F, -0.2182F);
        // 翼根 cube_r7
        addWingPart(wingR, "wing_r_r7", CubeListBuilder.create()
            .texOffs(0, 44).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            -13.0F, -6.0F, -1.0F, 0.0562F, 0.0668F, -2.4416F);
        // 上翼膜 cube_r2 的 -Z 半片
        addWingPart(wingR, "wing_r_r2", CubeListBuilder.create()
            .texOffs(24, 52).addBox(-8.0F, -10.0F, -1.0F, 9.0F, 10.0F, 1.0F, CubeDeformation.NONE),
            -14.0F, -23.0F, -4.0F, 0.0F, 0.0F, -2.0508F);
        // 中翼膜 cube_r3 的 -Z 半片
        addWingPart(wingR, "wing_r_r3", CubeListBuilder.create()
            .texOffs(44, 52).addBox(-8.0F, -6.0F, -1.0F, 9.0F, 6.0F, 1.0F, CubeDeformation.NONE),
            -11.0F, -12.0F, -3.0F, 0.0F, 0.0F, 0.5672F);
        // 下翼膜 cube_r4 的 -Z 半片
        addWingPart(wingR, "wing_r_r4", CubeListBuilder.create()
            .texOffs(48, 13).addBox(-8.0F, -4.0F, -1.0F, 9.0F, 4.0F, 3.0F, CubeDeformation.NONE),
            -11.0F, 4.0F, -2.0F, 0.0F, 0.0F, -0.2618F);
        // 翼尖骨刺 cube_r1 的 -Z 半片
        addWingPart(wingR, "wing_r_r1", CubeListBuilder.create()
            .texOffs(44, 59).addBox(-1.0F, -3.0F, -20.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            -24.0F, -16.0F, 15.0F, 0.0F, 0.0F, 0.5236F);

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(GargoyleRenderer.GargoyleRenderState state) {
        super.setupAnim(state);
        // 参照幻翼：cos 相位（约 0.13 rad/tick，周期约 48 tick）、±20° 幅度，
        // 左右肩胛翼组（含翼根组件）绕 X 轴反相上下扑扇；
        // 入夜螺旋升空时加快周期并加大幅度，白天石化时定格
        float flap;
        if (state.petrified) {
            flap = 0.0F;
        } else if (state.ascending) {
            flap = Mth.cos(state.flapPhase * 0.22F) * 0.58F;
        } else {
            flap = Mth.cos(state.flapPhase * 0.13F) * 0.35F;
        }
        this.wingLeft.xRot = -flap;
        this.wingRight.xRot = flap;
    }
}
