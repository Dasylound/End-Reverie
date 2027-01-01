package io.github.dasylound.end_reverie;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * 末影龙模型彻底重做：替换整个 createBodyLayer 的 MeshDefinition，
 * 保留原版全部部件名与初始姿态以兼容原版飞行/摆翼/摆尾动画，
 * 但几何全部重铸为长吻龙首、巨弯龙角、荆棘王冠背脊、粗壮龙躯龙尾、
 * 宽展膜翼与翼爪、三趾龙爪的巨龙造型。
 */
public final class DragonMeshFactory {

    private DragonMeshFactory() {}

    // 贴图专用 UV 区域（dragon.png 空白区 64..240, 160..224）
    private static final int UV_EYE = 0;          // 红眼在 (64,160)
    private static final int UV_HORN_U = 96, UV_HORN_V = 160;   // 黑红熔纹龙角
    private static final int UV_SPINE_U = 144, UV_SPINE_V = 160; // 赤红背棘
    private static final int UV_CLAW_U = 192, UV_CLAW_V = 160;   // 金红龙爪

    public static ModelPart createRoot() {
        return createLayer().bakeRoot();
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // ==================== 龙头：长吻 + 巨角 + 赤红龙眼 ====================
        PartDefinition head = root.addOrReplaceChild("head",
            CubeListBuilder.create()
                // 主头骨（更宽更高）
                .texOffs(112, 30).addBox(-9.0F, -9.0F, -12.0F, 18.0F, 18.0F, 18.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 长而上翘的龙吻（原版仅 16 长，加长到 22 并前伸至 -30）
                .texOffs(176, 44).addBox(-7.0F, -2.0F, -30.0F, 14.0F, 6.0F, 22.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 鼻梁高脊
                .texOffs(UV_HORN_U, UV_HORN_V).addBox(-2.2F, -5.0F, -28.0F, 4.4F, 4.0F, 18.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 鼻孔与鼻尖棘
                .texOffs(112, 0).addBox(-5.0F, -3.0F, -28.0F, 2.0F, 2.0F, 4.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(112, 0).addBox(3.0F, -3.0F, -28.0F, 2.0F, 2.0F, 4.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.2F, -2.0F, -32.0F, 2.4F, 3.0F, 3.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 赤红龙眼（左右）
                .texOffs(64, 160).addBox(-9.4F, -5.0F, -12.0F, 2.0F, 3.0F, 4.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(64, 160).addBox(7.4F, -5.0F, -12.0F, 2.0F, 3.0F, 4.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 宽厚眉骨
                .texOffs(176, 44).addBox(-10.0F, -9.5F, -15.0F, 5.0F, 3.0F, 10.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(176, 44).addBox(5.0F, -9.5F, -15.0F, 5.0F, 3.0F, 10.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 额顶王冠中棘
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.4F, -15.0F, -6.0F, 2.8F, 7.0F, 4.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-0.8F, -20.0F, -3.0F, 1.6F, 6.0F, 2.4F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 左右颊侧长刺
                .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-13.0F, -4.0F, -9.0F, 4.0F, 2.4F, 3.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(9.0F, -4.0F, -9.0F, 4.0F, 2.4F, 3.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-16.0F, -3.0F, -6.0F, 4.0F, 1.6F, 2.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(12.0F, -3.0F, -6.0F, 4.0F, 1.6F, 2.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F),
            PartPose.offset(0.0F, 20.0F, -62.0F));

        addDragonHorns(head);

        // 下颌：加长 + 獠牙 + 颌须骨刺
        head.addOrReplaceChild("jaw",
            CubeListBuilder.create()
                .texOffs(176, 65).addBox(-7.0F, 0.0F, -28.0F, 14.0F, 5.0F, 22.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-5.5F, -6.0F, -26.0F, 2.0F, 7.0F, 2.4F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(3.5F, -6.0F, -26.0F, 2.0F, 7.0F, 2.4F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-4.0F, -4.0F, -18.0F, 1.4F, 5.0F, 1.6F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(2.6F, -4.0F, -18.0F, 1.4F, 5.0F, 1.6F,
                    CubeDeformation.NONE, 1.0F, 1.0F),
            PartPose.offset(0.0F, 4.0F, -8.0F));

        // ==================== 粗壮颈椎 + 高棘 + 颈侧鬃刺 ====================
        for (int i = 0; i < 5; i++) {
            root.addOrReplaceChild("neck" + i,
                CubeListBuilder.create()
                    .texOffs(192, 104).addBox(-6.0F, -6.0F, -5.5F, 12.0F, 12.0F, 11.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(112, 30).addBox(-6.6F, -8.0F, -2.0F, 13.2F, 3.0F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.2F, -11.0F, -1.4F, 2.4F, 6.0F, 3.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-9.0F, -3.0F, -1.0F, 3.0F, 1.6F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(6.0F, -3.0F, -1.0F, 3.0F, 1.6F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offset(0.0F, 20.0F, -12.0F - i * 10.0F));
        }

        // ==================== 粗壮龙尾 + 背棘 + 尾端箭簇鳍 ====================
        for (int i = 0; i < 12; i++) {
            float taper = 1.0F - i * 0.045F;
            CubeListBuilder tail = CubeListBuilder.create()
                .texOffs(192, 104).addBox(-6.0F * taper, -6.0F * taper, -5.5F,
                    12.0F * taper, 12.0F * taper, 11.0F, CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.0F, -6.0F * taper - 5.0F, -1.2F,
                    2.0F, 5.5F, 2.6F, CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-7.5F * taper, -1.0F, -1.0F,
                    2.0F, 1.4F, 2.0F, CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(5.5F * taper, -1.0F, -1.0F,
                    2.0F, 1.4F, 2.0F, CubeDeformation.NONE, 1.0F, 1.0F);
            if (i == 11) {
                // 尾端巨型十字箭簇鳍
                tail.texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.2F, -11.0F, -2.0F,
                        2.4F, 12.0F, 7.0F, CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-8.0F, -1.6F, -1.0F,
                        16.0F, 3.2F, 6.0F, CubeDeformation.NONE, 1.0F, 1.0F);
            }
            root.addOrReplaceChild("tail" + i, tail,
                PartPose.offset(0.0F, 10.0F, 60.0F + i * 10.0F));
        }

        // ==================== 龙躯：宽厚胸廓 + 王冠背棘 + 腹甲 ====================
        PartDefinition body = root.addOrReplaceChild("body",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-14.0F, 0.0F, -18.0F, 28.0F, 28.0F, 68.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 胸甲与腹甲
                .texOffs(220, 53).addBox(-11.0F, -1.5F, -14.0F, 22.0F, 3.0F, 20.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(220, 53).addBox(-10.0F, -1.5F, 14.0F, 20.0F, 3.0F, 30.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 两侧肋骨甲片
                .texOffs(112, 30).addBox(-15.5F, 1.0F, -8.0F, 3.0F, 9.0F, 40.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(112, 30).addBox(12.5F, 1.0F, -8.0F, 3.0F, 9.0F, 40.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                // 背脊王冠棘（越靠前越高）
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.6F, -10.0F, -14.0F, 3.2F, 11.0F, 4.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.3F, -8.0F, 2.0F, 2.6F, 9.0F, 3.4F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.3F, -8.0F, 16.0F, 2.6F, 9.0F, 3.4F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.1F, -7.0F, 30.0F, 2.2F, 8.0F, 3.0F,
                    CubeDeformation.NONE, 1.0F, 1.0F)
                .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-0.9F, -6.0F, 42.0F, 1.8F, 7.0F, 2.6F,
                    CubeDeformation.NONE, 1.0F, 1.0F),
            PartPose.offset(0.0F, 3.0F, 8.0F));

        addDragonWings(body);
        addDragonLegs(body);

        EndReverie.logInfo("[DragonModel] rebuilt mesh baked");
        return LayerDefinition.create(mesh, 256, 256);
    }

    /** 一对后掠分叉巨龙角：根部粗壮、向上再向后弯，末梢带倒钩。 */
    private static void addDragonHorns(PartDefinition head) {
        for (int side = -1; side <= 1; side += 2) {
            String tag = side < 0 ? "left" : "right";
            float s = side;
            head.addOrReplaceChild("end_reverie_" + tag + "_horn",
                CubeListBuilder.create()
                    .texOffs(UV_HORN_U, UV_HORN_V)
                    .addBox(s * 5.0F - 2.6F, -19.0F, -5.0F, 5.2F, 12.0F, 6.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_HORN_U, UV_HORN_V)
                    .addBox(s * 7.0F - 2.2F, -27.0F, -1.0F, 4.4F, 10.0F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_HORN_U, UV_HORN_V)
                    .addBox(s * 9.0F - 1.8F, -33.0F, 4.0F, 3.6F, 8.0F, 4.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_SPINE_U, UV_SPINE_V)
                    .addBox(s * 10.5F - 1.0F, -39.0F, 9.0F, 2.0F, 7.0F, 2.6F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    // 分叉倒钩
                    .texOffs(UV_CLAW_U, UV_CLAW_V)
                    .addBox(s * 8.5F - 0.9F, -24.0F, 3.5F, 1.8F, 5.0F, 2.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        }
    }

    private static final float WING_ROOT_X = 14.0F;
    private static final float WING_LENGTH = 60.0F;
    private static final float WING_TIP_LENGTH = 62.0F;

    /**
     * 宽展蝠翼：加粗翼骨、加宽翼膜、三根翼尖骨爪。
     * 原版约定：left_wing 轴心在 +X、翼面从轴心向 +X 伸出；right_wing 轴心在 -X、翼面向 -X 伸出。
     * （原版动画里 rightWing 的旋转直接取 leftWing 的相反数，两侧必须朝相反方向展开才会对称扇动。）
     */
    private static void addDragonWings(PartDefinition body) {
        for (int side = -1; side <= 1; side += 2) {
            boolean left = side < 0;
            String tag = left ? "left" : "right";
            float dir = left ? 1.0F : -1.0F;

            CubeListBuilder wingBoxes = CubeListBuilder.create();
            addWingBox(wingBoxes, dir, 0.0F, -5.0F, -5.0F, WING_LENGTH, 10.0F, 10.0F, 112, 88);
            addWingBox(wingBoxes, dir, 0.0F, 0.0F, 2.0F, WING_LENGTH, 0.0F, 66.0F, 220, 53);
            addWingBox(wingBoxes, dir, 46.0F, -8.0F, -4.0F, 3.0F, 5.0F, 3.0F, UV_CLAW_U, UV_CLAW_V);
            PartDefinition wing = body.addOrReplaceChild(tag + "_wing", wingBoxes,
                PartPose.offset(dir * WING_ROOT_X, 2.0F, -6.0F));

            CubeListBuilder tipBoxes = CubeListBuilder.create();
            addWingBox(tipBoxes, dir, 0.0F, -3.0F, -3.0F, WING_TIP_LENGTH, 6.0F, 6.0F, 112, 136);
            addWingBox(tipBoxes, dir, 0.0F, 0.0F, 2.0F, WING_TIP_LENGTH, 0.0F, 70.0F, 220, 53);
            addWingBox(tipBoxes, dir, 58.0F, -6.0F, -1.0F, 7.0F, 2.0F, 2.2F, UV_CLAW_U, UV_CLAW_V);
            addWingBox(tipBoxes, dir, 63.0F, -10.0F, -0.8F, 2.2F, 5.0F, 1.8F, UV_SPINE_U, UV_SPINE_V);
            addWingBox(tipBoxes, dir, 56.0F, 1.0F, 8.0F, 6.0F, 1.6F, 2.0F, UV_CLAW_U, UV_CLAW_V);
            addWingBox(tipBoxes, dir, 54.0F, 1.0F, 20.0F, 5.0F, 1.4F, 1.8F, UV_CLAW_U, UV_CLAW_V);
            wing.addOrReplaceChild(tag + "_wing_tip", tipBoxes,
                PartPose.offset(dir * WING_LENGTH, 0.0F, 0.0F));
        }
    }

    /** 按方向镜像的立方体：dir=+1 从 x 向 +X 延伸，dir=-1 镜像到 -X 一侧（x 为距轴心的偏移）。 */
    private static void addWingBox(CubeListBuilder builder, float dir, float x, float y, float z,
                                   float w, float h, float d, int u, int v) {
        float bx = dir > 0 ? x : -x - w;
        builder.texOffs(u, v).addBox(bx, y, z, w, h, d, CubeDeformation.NONE, 1.0F, 1.0F);
    }

    /** 粗壮四肢与三趾龙爪（保持原版骨节名称与姿态）。 */
    private static void addDragonLegs(PartDefinition body) {
        for (int side = -1; side <= 1; side += 2) {
            String tag = side < 0 ? "left" : "right";
            PartDefinition frontLeg = body.addOrReplaceChild(tag + "_front_leg",
                CubeListBuilder.create()
                    .texOffs(112, 104).addBox(-5.0F, -5.0F, -5.0F, 10.0F, 24.0F, 10.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 5.0F, 2.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offsetAndRotation(side * 14.0F, 17.0F, -6.0F, 1.3F, 0.0F, 0.0F));

            PartDefinition frontTip = frontLeg.addOrReplaceChild(tag + "_front_leg_tip",
                CubeListBuilder.create()
                    .texOffs(226, 138).addBox(-3.6F, -1.0F, -3.6F, 7.2F, 24.0F, 7.2F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 20.0F, -1.0F, -0.5F, 0.0F, 0.0F));

            frontTip.addOrReplaceChild(tag + "_front_foot",
                CubeListBuilder.create()
                    .texOffs(144, 104).addBox(-5.0F, 0.0F, -12.0F, 10.0F, 5.0F, 16.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-5.0F, 0.0F, -16.0F, 2.0F, 2.0F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-1.0F, 0.0F, -17.0F, 2.0F, 2.0F, 6.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(3.0F, 0.0F, -16.0F, 2.0F, 2.0F, 5.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 23.0F, 0.0F, 0.75F, 0.0F, 0.0F));

            PartDefinition hindLeg = body.addOrReplaceChild(tag + "_hind_leg",
                CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-9.0F, -5.0F, -9.0F, 18.0F, 32.0F, 18.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_SPINE_U, UV_SPINE_V).addBox(-1.2F, -10.0F, -1.2F, 2.4F, 6.0F, 2.4F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offsetAndRotation(side * 18.0F, 13.0F, 34.0F, 1.0F, 0.0F, 0.0F));

            PartDefinition hindTip = hindLeg.addOrReplaceChild(tag + "_hind_leg_tip",
                CubeListBuilder.create()
                    .texOffs(196, 0).addBox(-7.0F, -2.0F, 0.0F, 14.0F, 32.0F, 14.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 32.0F, -4.0F, 0.5F, 0.0F, 0.0F));

            hindTip.addOrReplaceChild(tag + "_hind_foot",
                CubeListBuilder.create()
                    .texOffs(112, 0).addBox(-10.0F, 0.0F, -20.0F, 20.0F, 6.0F, 24.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-10.0F, 0.0F, -25.0F, 2.6F, 2.4F, 6.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(-1.3F, 0.0F, -26.0F, 2.6F, 2.4F, 7.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F)
                    .texOffs(UV_CLAW_U, UV_CLAW_V).addBox(7.4F, 0.0F, -25.0F, 2.6F, 2.4F, 6.0F,
                        CubeDeformation.NONE, 1.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 32.0F, -4.0F, 0.75F, 0.0F, 0.0F));
        }
    }
}
