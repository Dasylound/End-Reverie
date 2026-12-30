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
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 冰雪女皇模型：偏人类女性外貌的冰后造型（256×256 贴图）。
 * 银白长发 + 冰晶王冠、深蓝到冰蓝渐变的长礼服（毛绒裙边、冰凌冰珠、雪花纹）、
 * 背后双层拖尾、右手持冰晶法杖、左臂自然下垂。
 * 模型总高约 47.7 像素（约 2.98 格），与 {@code 0.9×2.8} 的碰撞箱匹配。
 */
@OnlyIn(Dist.CLIENT)
public class IceQueenModel extends EntityModel<LivingEntityRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ice_queen"), "main");

    private final ModelPart body;
    private final ModelPart torso;
    private final ModelPart head;
    private final ModelPart crownGem;
    private final ModelPart hairLow;
    private final ModelPart collarLeft;
    private final ModelPart collarRight;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart staff;
    private final ModelPart staffGem;
    private final ModelPart staffTip;
    private final ModelPart staffShardLeft;
    private final ModelPart staffShardRight;
    private final ModelPart skirt;
    private final ModelPart train;
    private final ModelPart trainTip;

    public IceQueenModel(ModelPart root) {
        super(root);
        this.body = root.getChild("body");
        this.torso = body.getChild("torso");
        this.head = torso.getChild("head");
        this.crownGem = head.getChild("crown").getChild("crown_gem");
        this.hairLow = head.getChild("hair_low");
        this.collarLeft = torso.getChild("collar_l");
        this.collarRight = torso.getChild("collar_r");
        this.rightArm = torso.getChild("right_arm");
        this.leftArm = torso.getChild("left_arm");
        this.staff = rightArm.getChild("staff");
        this.staffGem = staff.getChild("staff_gem");
        this.staffTip = staff.getChild("staff_tip");
        this.staffShardLeft = staff.getChild("staff_shard_l");
        this.staffShardRight = staff.getChild("staff_shard_r");
        this.skirt = body.getChild("skirt");
        this.train = skirt.getChild("train");
        this.trainTip = train.getChild("train_b");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition p_body = root.addOrReplaceChild("body", CubeListBuilder.create(),
            PartPose.offset(0.0F, 24.0F, 0.0F));

        PartDefinition p_skirt = p_body.addOrReplaceChild("skirt", CubeListBuilder.create()
                .texOffs(159, 0).addBox(-5.5F, 0.0F, -3.5F, 11.0F, 4.0F, 7.0F, CubeDeformation.NONE).texOffs(114, 0).addBox(-6.5F, 3.0F, -4.5F, 13.0F, 6.0F, 9.0F, CubeDeformation.NONE)
                .texOffs(59, 0).addBox(-8.0F, 8.0F, -5.5F, 16.0F, 9.0F, 11.0F, CubeDeformation.NONE).texOffs(0, 0).addBox(-8.5F, 16.0F, -6.0F, 17.0F, 4.0F, 12.0F, CubeDeformation.NONE)
                .texOffs(78, 38).addBox(1.4F, 18.0F, -7.6F, 2.0F, 2.0F, 3.0F, CubeDeformation.NONE).texOffs(89, 38).addBox(-3.4F, 18.0F, -7.6F, 2.0F, 2.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -20.0F, 0.0F));

        PartDefinition p_train = p_skirt.addOrReplaceChild("train", CubeListBuilder.create().texOffs(93, 21).addBox(-5.0F, 0.0F, -1.0F, 10.0F, 9.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, 0.2F, 3.3F, 0.16F, 0.0F, 0.0F));

        PartDefinition p_train_b = p_train.addOrReplaceChild("train_b", CubeListBuilder.create().texOffs(0, 21).addBox(-7.0F, 0.0F, -1.0F, 14.0F, 9.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.2F, 0.0F, 0.0F));

        PartDefinition p_torso = p_body.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(118, 21).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 4.0F, 4.0F, CubeDeformation.NONE).texOffs(143, 21).addBox(-3.0F, 4.0F, -2.0F, 6.0F, 4.0F, 4.0F, CubeDeformation.NONE)
                .texOffs(0, 38).addBox(-1.5F, -2.0F, -1.5F, 3.0F, 2.0F, 3.0F, CubeDeformation.NONE).texOffs(66, 21).addBox(-4.0F, 7.0F, -2.5F, 8.0F, 2.0F, 5.0F, CubeDeformation.NONE)
                .texOffs(181, 38).addBox(-1.0F, 7.4F, -2.9F, 2.0F, 1.0F, 1.0F, CubeDeformation.NONE).texOffs(188, 38).addBox(-1.0F, 1.6F, -2.6F, 2.0F, 2.0F, 1.0F, CubeDeformation.NONE)
                .texOffs(244, 38).addBox(2.2F, 9.6F, -4.9F, 1.0F, 3.0F, 1.0F, CubeDeformation.NONE).texOffs(249, 38).addBox(-3.2F, 9.2F, -4.9F, 1.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -29.0F, 0.0F));

        PartDefinition p_collar_b = p_torso.addOrReplaceChild("collar_b", CubeListBuilder.create().texOffs(164, 21).addBox(-4.5F, -2.0F, -0.5F, 9.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, 0.4F, 2.4F, -0.22F, 0.0F, 0.0F));

        PartDefinition p_collar_l = p_torso.addOrReplaceChild("collar_l", CubeListBuilder.create().texOffs(13, 38).addBox(0.0F, -2.0F, -2.2F, 1.0F, 2.0F, 5.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(4.5F, 0.4F, 0.6F, 0.0F, 0.0F, 0.2F));

        PartDefinition p_collar_r = p_torso.addOrReplaceChild("collar_r", CubeListBuilder.create().texOffs(26, 38).addBox(-1.0F, -2.0F, -2.2F, 1.0F, 2.0F, 5.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-4.5F, 0.4F, 0.6F, 0.0F, 0.0F, -0.2F));

        PartDefinition p_head = p_torso.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(33, 21).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, CubeDeformation.NONE).texOffs(185, 21).addBox(-4.0F, -8.0F, 4.0F, 8.0F, 12.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(0, 83).addBox(3.5F, -7.0F, -4.4F, 1.0F, 12.0F, 1.0F, CubeDeformation.NONE).texOffs(5, 83).addBox(-4.5F, -7.0F, -4.4F, 1.0F, 12.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -2.0F, 0.0F));

        PartDefinition p_hair_low = p_head.addOrReplaceChild("hair_low", CubeListBuilder.create().texOffs(206, 21).addBox(-3.0F, 0.0F, -1.0F, 6.0F, 6.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, 4.0F, 5.0F, -0.2F, 0.0F, 0.0F));

        PartDefinition p_crown = p_head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(196, 0).addBox(-4.5F, -2.0F, -4.5F, 9.0F, 2.0F, 9.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -8.0F, 0.0F));

        PartDefinition p_c_spike_fc = p_crown.addOrReplaceChild("c_spike_fc", CubeListBuilder.create().texOffs(195, 38).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -2.0F, -3.5F));

        PartDefinition p_c_spike_fml = p_crown.addOrReplaceChild("c_spike_fml", CubeListBuilder.create().texOffs(202, 38).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(2.2F, -2.0F, -3.0F, 0.0F, 0.0F, 0.1F));

        PartDefinition p_c_spike_fmr = p_crown.addOrReplaceChild("c_spike_fmr", CubeListBuilder.create().texOffs(209, 38).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-2.2F, -2.0F, -3.0F, 0.0F, 0.0F, -0.1F));

        PartDefinition p_c_spike_fol = p_crown.addOrReplaceChild("c_spike_fol", CubeListBuilder.create().texOffs(10, 83).addBox(0.0F, -3.0F, -1.0F, 1.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(3.8F, -2.0F, -2.2F, 0.0F, 0.0F, 0.22F));

        PartDefinition p_c_spike_for = p_crown.addOrReplaceChild("c_spike_for", CubeListBuilder.create().texOffs(15, 83).addBox(-1.0F, -3.0F, -1.0F, 1.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-3.8F, -2.0F, -2.2F, 0.0F, 0.0F, -0.22F));

        PartDefinition p_c_spike_sl = p_crown.addOrReplaceChild("c_spike_sl", CubeListBuilder.create().texOffs(20, 83).addBox(0.0F, -4.0F, -1.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(4.0F, -2.0F, 0.4F, 0.0F, 0.0F, 0.26F));

        PartDefinition p_c_spike_sr = p_crown.addOrReplaceChild("c_spike_sr", CubeListBuilder.create().texOffs(25, 83).addBox(-1.0F, -4.0F, -1.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-4.0F, -2.0F, 0.4F, 0.0F, 0.0F, -0.26F));

        PartDefinition p_c_spike_bc = p_crown.addOrReplaceChild("c_spike_bc", CubeListBuilder.create().texOffs(216, 38).addBox(-1.0F, -4.0F, 0.0F, 2.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, -2.0F, 3.5F, -0.12F, 0.0F, 0.0F));

        PartDefinition p_c_spike_bml = p_crown.addOrReplaceChild("c_spike_bml", CubeListBuilder.create().texOffs(223, 38).addBox(-1.0F, -3.0F, 0.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(2.2F, -2.0F, 3.0F, -0.12F, 0.0F, 0.1F));

        PartDefinition p_c_spike_bmr = p_crown.addOrReplaceChild("c_spike_bmr", CubeListBuilder.create().texOffs(230, 38).addBox(-1.0F, -3.0F, 0.0F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-2.2F, -2.0F, 3.0F, -0.12F, 0.0F, -0.1F));

        PartDefinition p_crown_gem = p_crown.addOrReplaceChild("crown_gem", CubeListBuilder.create().texOffs(100, 38).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, -7.7F, 0.0F, 0.0F, 0.785F, 0.0F));

        PartDefinition p_right_arm = p_torso.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(223, 21).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 3.0F, 4.0F, CubeDeformation.NONE).texOffs(109, 38).addBox(-1.0F, 1.0F, -1.0F, 2.0F, 3.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(118, 38).addBox(-1.0F, 4.0F, -1.0F, 2.0F, 4.0F, 2.0F, CubeDeformation.NONE).texOffs(39, 38).addBox(-1.5F, 7.0F, -1.5F, 3.0F, 4.0F, 3.0F, CubeDeformation.NONE)
                .texOffs(127, 38).addBox(-1.0F, 10.0F, -1.0F, 2.0F, 3.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-5.8F, 0.6F, 0.0F, -0.62F, 0.0F, 0.0F));

        PartDefinition p_staff = p_right_arm.addOrReplaceChild("staff", CubeListBuilder.create()
                .texOffs(163, 38).addBox(-1.0F, -22.0F, -1.0F, 2.0F, 42.0F, 2.0F, CubeDeformation.NONE).texOffs(172, 38).addBox(-1.0F, -23.0F, -1.0F, 2.0F, 1.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, 10.5F, -1.0F, 0.62F, 0.0F, 0.0F));

        PartDefinition p_staff_gem = p_staff.addOrReplaceChild("staff_gem", CubeListBuilder.create().texOffs(65, 38).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(0.0F, -25.2F, 0.0F, 0.0F, 0.785F, 0.785F));

        PartDefinition p_staff_tip = p_staff.addOrReplaceChild("staff_tip", CubeListBuilder.create().texOffs(237, 38).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -27.5F, 0.0F));

        PartDefinition p_staff_shard_l = p_staff.addOrReplaceChild("staff_shard_l", CubeListBuilder.create().texOffs(30, 83).addBox(0.0F, -4.0F, -1.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(1.8F, -23.3F, 0.0F, 0.0F, 0.0F, 0.58F));

        PartDefinition p_staff_shard_r = p_staff.addOrReplaceChild("staff_shard_r", CubeListBuilder.create().texOffs(35, 83).addBox(-1.0F, -4.0F, -1.0F, 1.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-1.8F, -23.3F, 0.0F, 0.0F, 0.0F, -0.58F));

        PartDefinition p_left_arm = p_torso.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(240, 21).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 3.0F, 4.0F, CubeDeformation.NONE).texOffs(136, 38).addBox(-1.0F, 1.0F, -1.0F, 2.0F, 3.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(145, 38).addBox(-1.0F, 4.0F, -1.0F, 2.0F, 4.0F, 2.0F, CubeDeformation.NONE).texOffs(52, 38).addBox(-1.5F, 7.0F, -1.5F, 3.0F, 4.0F, 3.0F, CubeDeformation.NONE)
                .texOffs(154, 38).addBox(-1.0F, 10.0F, -1.0F, 2.0F, 3.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(5.8F, 0.6F, 0.0F, -0.08F, 0.0F, -0.2F));
        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override
    public void setupAnim(LivingEntityRenderState state) {
        super.setupAnim(state);
        this.resetPose();

        float walk = state.walkAnimationSpeed;
        float pos = state.walkAnimationPos;
        float t = state.ageInTicks;
        float rad = (float) (Math.PI / 180.0);
        float swing = Mth.cos(pos * 0.6662F);
        float idle = Mth.sin(t * 0.055F);
        float sway = Mth.sin(t * 0.042F);

        // 头部跟随视线，随呼吸微微低头/侧倾
        this.head.yRot = state.yRot * rad * 0.75F;
        this.head.xRot = state.xRot * rad * 0.6F - idle * 0.012F;

        // 呼吸：上身轻微起伏、左右微摇，头部抵消摇动保持平稳，毛领随之开合
        this.torso.xRot = idle * 0.018F;
        this.torso.zRot = sway * 0.012F;
        this.head.zRot = -sway * 0.012F;
        this.collarLeft.zRot = 0.20F + idle * 0.02F;
        this.collarRight.zRot = -0.20F - idle * 0.02F;

        // 右手持杖：手臂随呼吸/步伐轻摆，法杖本身近乎竖直并跟着轻点地面
        float armDelta = swing * 0.06F * walk + idle * 0.02F;
        this.rightArm.xRot = -0.62F + armDelta;
        this.rightArm.zRot = sway * 0.02F;
        this.staff.xRot = 0.62F - armDelta * 0.9F;
        this.staff.zRot = -sway * 0.02F * 0.9F;

        // 法杖冰晶：主宝石脉动/缓转，杖尖与两片浮游晶片上下浮动、对称开合
        float pulse = 1.0F + Mth.sin(t * 0.085F) * 0.05F;
        this.staffGem.xScale = pulse;
        this.staffGem.yScale = pulse;
        this.staffGem.zScale = pulse;
        this.staffGem.yRot = 0.785F + Mth.sin(t * 0.05F) * 0.14F;
        this.staffTip.y = -27.5F + Mth.sin(t * 0.10F + 0.7F) * 0.25F;
        float open = Mth.sin(t * 0.09F) * 0.08F;
        this.staffShardLeft.y = -23.3F + Mth.sin(t * 0.075F + 0.4F) * 0.30F;
        this.staffShardLeft.zRot = 0.58F + open;
        this.staffShardRight.y = -23.3F + Mth.sin(t * 0.075F + 1.4F) * 0.30F;
        this.staffShardRight.zRot = -0.58F - open;

        // 左臂自然下垂，随步伐前后摆动
        this.leftArm.xRot = -0.08F + swing * 0.42F * walk + idle * 0.03F;
        this.leftArm.zRot = -0.20F - walk * 0.04F + Mth.sin(t * 0.05F + 0.6F) * 0.02F;

        // 长裙与拖尾：行走时裙摆轻晃、拖尾向后飘起
        this.skirt.zRot = swing * 0.03F * walk + sway * 0.006F;
        this.skirt.xRot = idle * 0.008F;
        this.train.xRot = 0.16F + walk * 0.12F + Mth.sin(t * 0.06F) * 0.035F;
        this.train.zRot = swing * 0.05F * walk;
        this.trainTip.xRot = 0.20F + walk * 0.16F + Mth.sin(t * 0.06F - 0.9F) * 0.05F;
        this.trainTip.zRot = swing * 0.07F * walk;

        // 后发轻摆；王冠主宝石悬浮起伏并缓慢自转
        this.hairLow.xRot = -0.20F + walk * 0.05F + Mth.sin(t * 0.05F + 1.1F) * 0.03F;
        this.crownGem.y = -7.7F + Mth.sin(t * 0.08F) * 0.35F;
        this.crownGem.yRot = 0.785F + t * 0.02F;
    }
}
