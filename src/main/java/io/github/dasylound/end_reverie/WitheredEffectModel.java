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
    private static final int UV_BRANCH_U = 64;       // 断茬枝 (64,0)-(128,64)
    private static final int UV_VINE_U = 64, UV_VINE_V = 64; // 枯藤 (64,64)-(112,128)

    public static final class PartModel extends EntityModel<WitheredEffectRenderer.WitheredEffectRenderState> {
        public PartModel(ModelPart root) {
            super(root);
        }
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

}
