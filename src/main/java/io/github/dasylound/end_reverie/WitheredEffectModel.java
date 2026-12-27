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
 * 葬枯枝爪四种枯木异象的程序化模型：
 * 枯树（深褐扭曲主干与分叉枯枝）、枯手骨（五指骨爪）、枯藤（双股交织）、木龙（龙首长吻巨角双翼）。
 * 共用 64×64 分区贴图 textures/entity/withered_wood.png。
 */
@OnlyIn(Dist.CLIENT)
public final class WitheredEffectModel {

    private WitheredEffectModel() {}

    public static final class PartModel extends EntityModel<WitheredEffectRenderer.WitheredEffectRenderState> {
        public PartModel(ModelPart root) {
            super(root);
        }
    }

    /** 0 枯树：5 格高扭曲主干 + 分叉枯枝 + 盘根，无叶。 */
    public static PartModel tree() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("trunk", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-3.0F, -64.0F, -3.0F, 6.0F, 64.0F, 6.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-6.0F, -4.0F, -6.0F, 12.0F, 4.0F, 12.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-2.0F, -72.0F, -2.0F, 4.0F, 12.0F, 4.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        root.addOrReplaceChild("branch_left", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-14.0F, -78.0F, -2.5F, 12.0F, 4.0F, 5.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-18.0F, -86.0F, -2.0F, 4.0F, 10.0F, 4.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.38F));
        root.addOrReplaceChild("branch_right", CubeListBuilder.create()
            .texOffs(0, 0).addBox(2.0F, -82.0F, -2.5F, 13.0F, 4.0F, 5.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(13.0F, -90.0F, -2.0F, 4.0F, 10.0F, 4.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.42F));
        root.addOrReplaceChild("branch_back", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-2.0F, -68.0F, 2.0F, 4.0F, 4.0F, 13.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-2.0F, -74.0F, 13.0F, 3.0F, 8.0F, 3.0F, CubeDeformation.NONE),
            PartPose.rotation(0.25F, 0.0F, 0.0F));
        return new PartModel(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    /** 1 枯手骨：自地下探出的苍白骨掌与五根长指，指节尖锐。 */
    public static PartModel hand() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("palm", CubeListBuilder.create()
            .texOffs(32, 0).addBox(-6.0F, -12.0F, -3.0F, 12.0F, 12.0F, 6.0F, CubeDeformation.NONE)
            .texOffs(32, 0).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 8.0F, 4.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        // 五指：左右外张、中央最长，指端向前内扣
        root.addOrReplaceChild("finger_1", CubeListBuilder.create()
            .texOffs(32, 0).addBox(-9.0F, -26.0F, -1.5F, 3.0F, 16.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(32, 0).addBox(-10.0F, -30.0F, -1.0F, 2.0F, 5.0F, 2.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.28F));
        root.addOrReplaceChild("finger_2", CubeListBuilder.create()
            .texOffs(32, 0).addBox(-5.5F, -30.0F, -1.5F, 3.0F, 20.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(32, 0).addBox(-6.0F, -34.0F, -1.0F, 2.0F, 5.0F, 2.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.12F));
        root.addOrReplaceChild("finger_3", CubeListBuilder.create()
            .texOffs(32, 0).addBox(-1.5F, -32.0F, -1.5F, 3.0F, 22.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(32, 0).addBox(-1.0F, -36.0F, -1.0F, 2.0F, 5.0F, 2.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        root.addOrReplaceChild("finger_4", CubeListBuilder.create()
            .texOffs(32, 0).addBox(2.5F, -29.0F, -1.5F, 3.0F, 19.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(32, 0).addBox(3.0F, -33.0F, -1.0F, 2.0F, 5.0F, 2.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.12F));
        root.addOrReplaceChild("finger_5", CubeListBuilder.create()
            .texOffs(32, 0).addBox(6.0F, -24.0F, -1.5F, 3.0F, 14.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(32, 0).addBox(7.0F, -28.0F, -1.0F, 2.0F, 5.0F, 2.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.3F));
        return new PartModel(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    /** 2 枯藤：两只手骨之间交织缠绕的暗青枯藤。 */
    public static PartModel vine() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        for (int i = 0; i < 6; i++) {
            float y = -i * 7.0F;
            float shift = (i % 2 == 0) ? -2.0F : 2.0F;
            root.addOrReplaceChild("strand_a_" + i, CubeListBuilder.create()
                .texOffs(0, 32).addBox(shift - 6.0F, y - 8.0F, -2.0F, 12.0F, 3.0F, 4.0F, CubeDeformation.NONE),
                PartPose.rotation(0.0F, 0.0F, (i % 2 == 0) ? 0.35F : -0.35F));
            root.addOrReplaceChild("strand_b_" + i, CubeListBuilder.create()
                .texOffs(0, 32).addBox(-shift - 6.0F, y - 8.0F, 1.0F, 12.0F, 3.0F, 4.0F, CubeDeformation.NONE),
                PartPose.rotation(0.0F, 0.0F, (i % 2 == 0) ? -0.35F : 0.35F));
        }
        return new PartModel(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    /** 3 木龙：长吻龙首、赤红龙眼、后掠枯枝龙角、扭曲长颈、展开枯木双翼与长尾。 */
    public static PartModel dragon() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // 龙首与长吻
        root.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-6.0F, -10.0F, -14.0F, 12.0F, 10.0F, 14.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-4.0F, -5.0F, -24.0F, 8.0F, 5.0F, 11.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-2.0F, -12.0F, -10.0F, 4.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            // 赤红龙眼（贴图 50,34 区）
            .texOffs(50, 34).addBox(-6.4F, -7.0F, -13.0F, 2.0F, 2.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(50, 34).addBox(4.4F, -7.0F, -13.0F, 2.0F, 2.0F, 3.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        // 枯枝双角
        root.addOrReplaceChild("horn_l", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-10.0F, -21.0F, -9.0F, 3.0F, 12.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-14.0F, -25.0F, -7.0F, 3.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.35F));
        root.addOrReplaceChild("horn_r", CubeListBuilder.create()
            .texOffs(0, 0).addBox(7.0F, -21.0F, -9.0F, 3.0F, 12.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(11.0F, -25.0F, -7.0F, 3.0F, 6.0F, 3.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.35F));
        // 长颈与龙躯
        root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-4.0F, -4.0F, -1.0F, 8.0F, 8.0F, 12.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-7.0F, -7.0F, 10.0F, 14.0F, 12.0F, 18.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-1.5F, -11.0F, 14.0F, 3.0F, 5.0F, 3.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-1.5F, -11.0F, 21.0F, 3.0F, 5.0F, 3.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        // 双翼：枯枝骨架展开
        root.addOrReplaceChild("wing_l", CubeListBuilder.create()
            .texOffs(0, 32).addBox(-26.0F, -14.0F, 12.0F, 22.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(0, 32).addBox(-34.0F, -10.0F, 17.0F, 12.0F, 3.0F, 9.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-7.0F, -13.0F, 11.0F, 4.0F, 4.0F, 12.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, -0.25F));
        root.addOrReplaceChild("wing_r", CubeListBuilder.create()
            .texOffs(0, 32).addBox(4.0F, -14.0F, 12.0F, 22.0F, 3.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(0, 32).addBox(22.0F, -10.0F, 17.0F, 12.0F, 3.0F, 9.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(3.0F, -13.0F, 11.0F, 4.0F, 4.0F, 12.0F, CubeDeformation.NONE),
            PartPose.rotation(0.0F, 0.0F, 0.25F));
        // 长尾
        root.addOrReplaceChild("tail", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-3.0F, -3.0F, 27.0F, 6.0F, 6.0F, 12.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-2.0F, -2.0F, 38.0F, 4.0F, 4.0F, 10.0F, CubeDeformation.NONE)
            .texOffs(0, 0).addBox(-1.0F, -1.0F, 47.0F, 2.0F, 2.0F, 8.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        return new PartModel(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }
}
