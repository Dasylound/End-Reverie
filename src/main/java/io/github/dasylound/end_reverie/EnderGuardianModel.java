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
 * 末影守卫模型：5 格高的高大末影人形黑红重甲卫士。
 * 保留末影人标志性的方正头颅、细长躯干与超长四肢，整体按 1.7 倍放大并加厚肩甲与四肢，
 * 配合 300 血与宽厚碰撞箱，形成「高大健壮的末影人」轮廓。
 * 贴图见 textures/entity/ender_guardian.png（128×128）。
 */
@OnlyIn(Dist.CLIENT)
public class EnderGuardianModel extends EntityModel<EnderGuardianRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ender_guardian"), "main");

    private final ModelPart bbMain;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public EnderGuardianModel(ModelPart root) {
        super(root);
        this.bbMain = root.getChild("bb_main");
        this.body = this.bbMain.getChild("body");
        this.head = this.body.getChild("head");
        this.rightArm = this.body.getChild("right_arm");
        this.leftArm = this.body.getChild("left_arm");
        this.rightLeg = this.bbMain.getChild("right_leg");
        this.leftLeg = this.bbMain.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // 脚底为 y=24，头顶为 y=-56，总高 80 像素 = 5.0 格
        PartDefinition bbMain = root.addOrReplaceChild("bb_main",
            CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

        // 躯干：24 像素高（1.5 格）、16 像素宽，末端接 40 像素长腿
        PartDefinition body = bbMain.addOrReplaceChild("body",
            CubeListBuilder.create()
                .texOffs(0, 24).addBox(-8.0F, -24.0F, -4.0F, 16.0F, 24.0F, 8.0F, CubeDeformation.NONE)
                // 胸前红色竖脊与核心
                .texOffs(0, 48).addBox(-2.0F, -18.0F, 4.0F, 4.0F, 14.0F, 1.0F, CubeDeformation.NONE)
                .texOffs(0, 64).addBox(-3.0F, -14.0F, 4.5F, 6.0F, 6.0F, 1.0F, CubeDeformation.NONE)
                // 腰甲红边
                .texOffs(0, 24).addBox(-8.5F, -4.0F, -4.5F, 17.0F, 3.0F, 9.0F, CubeDeformation.NONE)
                // 左右厚肩甲
                .texOffs(56, 0).addBox(-13.0F, -24.0F, -5.0F, 5.0F, 8.0F, 10.0F, CubeDeformation.NONE)
                .texOffs(56, 0).addBox(8.0F, -24.0F, -5.0F, 5.0F, 8.0F, 10.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -40.0F, 0.0F));

        // 方正末影人头颅：12×16×12，黑底 + 红色发光眼缝 + 额甲红纹
        body.addOrReplaceChild("head",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6.0F, -16.0F, -6.0F, 12.0F, 16.0F, 12.0F, CubeDeformation.NONE)
                .texOffs(0, 48).addBox(-4.5F, -9.0F, 6.0F, 2.8F, 2.0F, 0.6F, CubeDeformation.NONE)
                .texOffs(0, 48).addBox(1.7F, -9.0F, 6.0F, 2.8F, 2.0F, 0.6F, CubeDeformation.NONE)
                .texOffs(0, 48).addBox(-5.0F, -14.0F, 6.0F, 10.0F, 1.5F, 0.6F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -24.0F, 0.0F));

        // 超长手臂：42 像素，从肩部垂至小腿，末端加宽形成重甲拳
        CubeListBuilder armCubes = CubeListBuilder.create()
            .texOffs(32, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 42.0F, 5.0F, CubeDeformation.NONE)
            .texOffs(56, 8).addBox(-3.0F, 34.0F, -3.0F, 6.0F, 8.0F, 6.0F, CubeDeformation.NONE)
            .texOffs(0, 48).addBox(-3.2F, 16.0F, -3.2F, 6.4F, 3.0F, 6.4F, CubeDeformation.NONE);
        body.addOrReplaceChild("right_arm", armCubes, PartPose.offset(-12.0F, -22.0F, 0.0F));
        body.addOrReplaceChild("left_arm", armCubes, PartPose.offset(12.0F, -22.0F, 0.0F));

        // 修长粗壮双腿：40 像素（2.5 格），带膝甲红环与重靴
        CubeListBuilder legCubes = CubeListBuilder.create()
            .texOffs(32, 48).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 40.0F, 6.0F, CubeDeformation.NONE)
            .texOffs(0, 48).addBox(-3.3F, 18.0F, -3.3F, 6.6F, 3.0F, 6.6F, CubeDeformation.NONE)
            .texOffs(56, 16).addBox(-3.5F, 33.0F, -3.5F, 7.0F, 7.0F, 7.0F, CubeDeformation.NONE);
        bbMain.addOrReplaceChild("right_leg", legCubes, PartPose.offset(-4.0F, -40.0F, 0.0F));
        bbMain.addOrReplaceChild("left_leg", legCubes, PartPose.offset(4.0F, -40.0F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(EnderGuardianRenderState state) {
        super.setupAnim(state);
        float deg = (float) (Math.PI / 180.0F);
        this.head.yRot = state.yRot * deg;
        this.head.xRot = state.xRot * deg;

        float pos = state.walkAnimationPos;
        float speed = state.walkAnimationSpeed;
        this.rightArm.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.1F * speed * 0.5F;
        this.leftArm.xRot = Mth.cos(pos * 0.6662F) * 1.1F * speed * 0.5F;
        this.rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.0F * speed * 0.5F;
        this.leftLeg.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.0F * speed * 0.5F;

        if (state.attackTime > 0.0F) {
            float lift = Mth.sin(state.attackTime * (float) Math.PI);
            this.rightArm.xRot = -1.6F * lift;
            this.leftArm.xRot = -1.6F * lift;
        }
    }
}
