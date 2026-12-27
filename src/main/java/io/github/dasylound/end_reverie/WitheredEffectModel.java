package io.github.dasylound.end_reverie;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 葬枯枝爪四种枯木异象的程序化模型（128×128 分区贴图 withered_wood.png）。
 * 所有 cube 均拆分为短段，UV 严格落在各自色区内，杜绝溢出导致的隐形/错色。
 * 坐标以脚底 y=0 为原点，向上为负 y。
 */
@OnlyIn(Dist.CLIENT)
public final class WitheredEffectModel {

    private WitheredEffectModel() {}

    // 贴图分区（128×128）
    private static final int UV_BARK = 0;          // 枯木 (0,0)-(64,128)
    private static final int UV_BRANCH_U = 64;       // 陈旧骨 (64,0)-(128,64)
    private static final int UV_VINE_U = 64, UV_VINE_V = 64; // 枯藤 (64,64)-(112,128)
    private static final int UV_EYE_U = 114, UV_EYE_V = 66;  // 赤红龙眼 (112,64)-(128,80)

    public static final class PartModel extends EntityModel<WitheredEffectRenderer.WitheredEffectRenderState> {
        public PartModel(ModelPart root) {
            super(root);
        }
    }

    /** 0 枯树：7 格高三段扭曲主干 + 四条盘根 + 六条主枝分叉，粗壮矗立。 */
    public static PartModel tree() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // 三段扭曲主干（每段 10×32×10，UV 40×84 不溢出）
        root.addOrReplaceChild("trunk_base", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-5.5F, -32.0F, -5.5F, 11.0F, 32.0F, 11.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        root.addOrReplaceChild("trunk_mid", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-5.0F, -64.0F, -4.5F, 10.0F, 32.0F, 10.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.06F));
        root.addOrReplaceChild("trunk_top", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-4.5F, -96.0F, -4.0F, 9.0F, 32.0F, 9.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.07F));
        // 四条盘根
        for (int i = 0; i < 4; i++) {
            float ang = i * (float) (Math.PI / 2.0) + 0.35F;
            PartDefinition r = root.addOrReplaceChild("root_" + i, CubeListBuilder.create()
                .texOffs(UV_BARK, 0).addBox(-7.0F, -6.0F, -3.0F, 14.0F, 6.0F, 6.0F, CubeDeformation.NONE)
                .texOffs(UV_BARK, 0).addBox(5.0F, -4.0F, -2.0F, 8.0F, 4.0F, 4.0F, CubeDeformation.NONE),
                PartPose.rotation(0.0F, ang, 0.18F));
        }
        // 六条主枝：每条两段折弯，带断茬小叉
        float[][] branches = {
            {-0.55F, 0.0F, -46.0F, 1.0F}, {0.62F, 0.5F, -56.0F, -1.0F},
            {-0.35F, 1.6F, -72.0F, 1.0F}, {0.48F, 2.4F, -80.0F, -1.0F},
            {-0.60F, 3.5F, -92.0F, 1.0F}, {0.28F, 4.7F, -98.0F, -1.0F}
        };
        for (int i = 0; i < branches.length; i++) {
            float pitch = branches[i][0], yaw = branches[i][1], y = branches[i][2], dir = branches[i][3];
            root.addOrReplaceChild("branch_" + i, CubeListBuilder.create()
                .texOffs(UV_BARK, 0).addBox(dir > 0 ? 0.0F : -14.0F, -5.0F, -2.5F, 14.0F, 5.0F, 5.0F, CubeDeformation.NONE)
                .texOffs(UV_BARK, 0).addBox(dir > 0 ? 12.0F : -20.0F, -15.0F, -2.0F, 8.0F, 11.0F, 4.0F, CubeDeformation.NONE)
                .texOffs(UV_BARK, 0).addBox(dir > 0 ? 8.0F : -12.0F, -11.0F, 2.0F, 4.0F, 8.0F, 4.0F, CubeDeformation.NONE),
                PartPose.offsetAndRotation(0.0F, y, 0.0F, 0.0F, yaw, pitch));
        }
        return new PartModel(LayerDefinition.create(mesh, 128, 128).bakeRoot());
    }

    /** 1 枯掌枝：掌骨形状的枯枝（不是骨头！），深褐树皮与断茬分叉，自地下探出擒拿。 */
    public static PartModel hand() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // 掌部：一节粗扭曲枯木，带节疤与侧生断茬
        root.addOrReplaceChild("palm", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-7.0F, -14.0F, -3.5F, 14.0F, 14.0F, 7.0F, CubeDeformation.NONE)
            .texOffs(UV_BRANCH_U, 0).addBox(-9.0F, -10.0F, -2.0F, 3.0F, 5.0F, 4.0F, CubeDeformation.NONE)
            .texOffs(UV_BRANCH_U, 0).addBox(6.0F, -8.0F, -2.0F, 3.0F, 4.0F, 4.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        root.addOrReplaceChild("wrist", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-3.5F, 0.0F, -2.5F, 7.0F, 10.0F, 5.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        // 五指：粗细不一的枯枝分叉，带侧生小刺与折断尖茬，绝非平滑骨节
        float[][] fingers = {
            {-10.5F, -36.0F, 0.30F}, {-5.5F, -40.0F, 0.12F},
            {-0.5F, -42.0F, 0.0F}, {4.5F, -39.0F, -0.12F}, {9.5F, -34.0F, -0.30F}
        };
        for (int i = 0; i < fingers.length; i++) {
            float x = fingers[i][0], top = fingers[i][1], tilt = fingers[i][2];
            root.addOrReplaceChild("finger_" + i, CubeListBuilder.create()
                .texOffs(UV_BRANCH_U, 0).addBox(-2.2F, -14.0F, -2.2F, 4.4F, 14.0F, 4.4F, CubeDeformation.NONE)
                .texOffs(UV_BRANCH_U, 0).addBox(-1.6F, -26.0F, -1.6F, 3.2F, 13.0F, 3.2F, CubeDeformation.NONE)
                .texOffs(UV_BRANCH_U, 0).addBox(-1.2F, -30.0F, 1.2F, 2.4F, 5.0F, 2.4F, CubeDeformation.NONE)
                .texOffs(UV_BRANCH_U, 0).addBox(1.2F, -20.0F, -1.0F, 2.2F, 5.0F, 2.2F, CubeDeformation.NONE),
                PartPose.offsetAndRotation(x, top, 0.0F, 0.15F, 0.0F, tilt));
        }
        return new PartModel(LayerDefinition.create(mesh, 128, 128).bakeRoot());
    }

    /** 2 枯藤：双股暗褐绿枯藤螺旋交织，粗壮可见。 */
    public static PartModel vine() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        for (int i = 0; i < 7; i++) {
            float y = -i * 8.0F;
            float shift = (i % 2 == 0) ? -3.0F : 3.0F;
            root.addOrReplaceChild("strand_a_" + i, CubeListBuilder.create()
                .texOffs(UV_VINE_U, UV_VINE_V).addBox(shift - 7.0F, -9.0F, -3.0F, 14.0F, 4.0F, 6.0F, CubeDeformation.NONE),
                PartPose.rotation(0.0F, 0.0F, (i % 2 == 0) ? 0.42F : -0.42F));
            root.addOrReplaceChild("strand_b_" + i, CubeListBuilder.create()
                .texOffs(UV_VINE_U, UV_VINE_V).addBox(-shift - 7.0F, -9.0F, 1.0F, 14.0F, 4.0F, 6.0F, CubeDeformation.NONE),
                PartPose.rotation(0.0F, 0.0F, (i % 2 == 0) ? -0.42F : 0.42F));
        }
        return new PartModel(LayerDefinition.create(mesh, 128, 128).bakeRoot());
    }

    /** 3 木龙：长吻龙头、赤红龙眼、枯枝巨角、扭曲长颈、七格展翼与长尾。 */
    public static PartModel dragon() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-8.0F, -12.0F, -16.0F, 16.0F, 12.0F, 16.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-5.0F, -6.0F, -28.0F, 10.0F, 6.0F, 13.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-3.0F, -15.0F, -12.0F, 6.0F, 4.0F, 12.0F, CubeDeformation.NONE)
            .texOffs(UV_EYE_U, UV_EYE_V).addBox(-8.6F, -9.0F, -15.0F, 2.5F, 2.5F, 4.0F, CubeDeformation.NONE)
            .texOffs(UV_EYE_U, UV_EYE_V).addBox(6.1F, -9.0F, -15.0F, 2.5F, 2.5F, 4.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        root.addOrReplaceChild("horn_l", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-13.0F, -28.0F, -11.0F, 4.0F, 16.0F, 4.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-19.0F, -34.0F, -8.0F, 7.0F, 4.0F, 4.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.4F));
        root.addOrReplaceChild("horn_r", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(9.0F, -28.0F, -11.0F, 4.0F, 16.0F, 4.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(12.0F, -34.0F, -8.0F, 7.0F, 4.0F, 4.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.4F));
        // 长颈 2 段 + 龙躯 2 段
        root.addOrReplaceChild("neck", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-5.0F, -6.0F, 0.0F, 10.0F, 10.0F, 14.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-6.0F, -7.0F, 13.0F, 12.0F, 11.0F, 14.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-8.0F, -9.0F, 26.0F, 16.0F, 14.0F, 16.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-6.0F, -7.0F, 41.0F, 12.0F, 11.0F, 14.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-2.0F, -13.0F, 30.0F, 4.0F, 5.0F, 4.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-2.0F, -13.0F, 42.0F, 4.0F, 5.0F, 4.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        // 双翼：每侧三段，展开约 7 格
        root.addOrReplaceChild("wing_l", CubeListBuilder.create()
            .texOffs(UV_VINE_U, UV_VINE_V).addBox(-20.0F, -16.0F, 24.0F, 12.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(UV_VINE_U, UV_VINE_V).addBox(-32.0F, -13.0F, 27.0F, 12.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(UV_VINE_U, UV_VINE_V).addBox(-44.0F, -9.0F, 30.0F, 12.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-9.0F, -15.0F, 26.0F, 5.0F, 5.0F, 14.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.22F));
        root.addOrReplaceChild("wing_r", CubeListBuilder.create()
            .texOffs(UV_VINE_U, UV_VINE_V).addBox(8.0F, -16.0F, 24.0F, 12.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(UV_VINE_U, UV_VINE_V).addBox(20.0F, -13.0F, 27.0F, 12.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(UV_VINE_U, UV_VINE_V).addBox(32.0F, -9.0F, 30.0F, 12.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(4.0F, -15.0F, 26.0F, 5.0F, 5.0F, 14.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.22F));
        // 长尾 3 段
        root.addOrReplaceChild("tail", CubeListBuilder.create()
            .texOffs(UV_BARK, 0).addBox(-4.0F, -4.0F, 54.0F, 8.0F, 8.0F, 14.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-3.0F, -3.0F, 67.0F, 6.0F, 6.0F, 14.0F, CubeDeformation.NONE)
            .texOffs(UV_BARK, 0).addBox(-2.0F, -2.0F, 80.0F, 4.0F, 4.0F, 12.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        return new PartModel(LayerDefinition.create(mesh, 128, 128).bakeRoot());
    }
}
