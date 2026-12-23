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
 * 狼人模型：烘焙自桌面 Blockbench「model 狼人.bbmodel」（25 cube、128×128 UV）。
 * Blockbench -> Minecraft 坐标：(x,y,z)->(-x,-y,z)，旋转 (rx,ry,rz)->(-rx,-ry,rz)，
 * 1.21.11 LivingEntityRenderer 提交模型前执行 scale(-1,-1,1) 与 translate(0,-1.501,0)，
 * 即模型局部 y=+24（1.5 格）才对应实体脚底 y=0；bb_main 偏移 (0,48,0) 使足底落在实体脚底（不悬空、不埋地）。
 *
 * 联动分组（严格按用户要求）：
 * - upper_body：胸 + 腰 + 头组 + 双臂，撕咬时整体前倾，前倾轴在腰胸交界；
 * - head_group：头 + 下颚 + 颈 + 双耳，撕咬时随上身前探并做张嘴闭合（jaw 绕下颌关节）；
 * - arm_l / arm_r：肩 + 大臂 + 小臂 + 爪 4 部件作为一整组，爪击时整体协同挥出，不拆散；
 * - leg_l / leg_r：大腿 + 小腿 + 脚掌，走路交替摆动；
 * - tail：尾根 + 尾中 + 尾尖，持续上下摇摆。
 */
@OnlyIn(Dist.CLIENT)
public class WerewolfModel extends EntityModel<WerewolfRenderer.WerewolfRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "werewolf"), "main");

    private final ModelPart upperBody;
    private final ModelPart headGroup;
    private final ModelPart jaw;
    private final ModelPart armLeft;
    private final ModelPart armRight;
    private final ModelPart legLeft;
    private final ModelPart legRight;
    private final ModelPart tail;

    public WerewolfModel(ModelPart root) {
        super(root);
        ModelPart bbMain = root.getChild("bb_main");
        this.upperBody = bbMain.getChild("upper_body");
        this.legLeft = bbMain.getChild("leg_l");
        this.legRight = bbMain.getChild("leg_r");
        this.tail = bbMain.getChild("tail");
        this.headGroup = this.upperBody.getChild("head_group");
        this.jaw = this.headGroup.getChild("jaw");
        this.armLeft = this.upperBody.getChild("arm_l");
        this.armRight = this.upperBody.getChild("arm_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();
        PartDefinition bbMain = partdefinition.addOrReplaceChild("bb_main",
            CubeListBuilder.create(), PartPose.offset(0.0F, 48.0F, 0.0F));

        // 上半身前倾组（胸 + 腰 + 头组 + 双臂）
        PartDefinition upperBody = bbMain.addOrReplaceChild("upper_body",
            CubeListBuilder.create(), PartPose.offset(-3F, -50F, 0F));

        // 张嘴闭合组（头 + 下颚 + 颈 + 双耳）
        PartDefinition headGroup = upperBody.addOrReplaceChild("head_group",
            CubeListBuilder.create(), PartPose.offset(1F, -13F, 0F));
        PartDefinition jaw = headGroup.addOrReplaceChild("jaw",
            CubeListBuilder.create(), PartPose.offset(3F, 2F, 0F));

        // 左/右整臂组（肩 + 大臂 + 小臂 + 爪，4 部件协同）
        PartDefinition armLeft = upperBody.addOrReplaceChild("arm_l",
            CubeListBuilder.create(), PartPose.offset(3F, -9F, 7F));
        PartDefinition armRight = upperBody.addOrReplaceChild("arm_r",
            CubeListBuilder.create(), PartPose.offset(3F, -9F, -7F));

        // 左/右腿组（大腿 + 小腿 + 脚掌）
        PartDefinition legLeft = bbMain.addOrReplaceChild("leg_l",
            CubeListBuilder.create(), PartPose.offset(-8F, -44F, 7F));
        PartDefinition legRight = bbMain.addOrReplaceChild("leg_r",
            CubeListBuilder.create(), PartPose.offset(-8F, -44F, -7F));

        // 尾巴摇摆组（尾根 + 尾中 + 尾尖）
        PartDefinition tail = bbMain.addOrReplaceChild("tail",
            CubeListBuilder.create(), PartPose.offset(-8F, -46F, 0F));


        // upper_body
        PartDefinition cube_0 = upperBody.addOrReplaceChild("cube_0", CubeListBuilder.create().texOffs(0, 0).addBox(-8F, -9F, -1F, 9F, 9F, 12F, CubeDeformation.NONE), PartPose.offsetAndRotation(2F, -3F, -5F, 0F, 0F, 0.21817F));
        PartDefinition cube_1 = upperBody.addOrReplaceChild("cube_1", CubeListBuilder.create().texOffs(36, 21).addBox(-6F, -6F, -1F, 7F, 6F, 8F, CubeDeformation.NONE), PartPose.offset(1F, 2F, -3F));
        PartDefinition cube_2 = upperBody.addOrReplaceChild("cube_2", CubeListBuilder.create().texOffs(0, 21).addBox(-7F, -6F, -1F, 8F, 6F, 10F, CubeDeformation.NONE), PartPose.offsetAndRotation(0F, 7F, -4F, 0F, 0F, 0.30543F));

        // head_group
        PartDefinition cube_5 = headGroup.addOrReplaceChild("cube_5", CubeListBuilder.create().texOffs(0, 47).addBox(-3F, -3F, -1F, 4F, 3F, 8F, CubeDeformation.NONE), PartPose.offset(0F, 0F, -3F));
        PartDefinition cube_3 = headGroup.addOrReplaceChild("cube_3", CubeListBuilder.create().texOffs(0, 37).addBox(-8F, -6F, -1F, 9F, 4F, 6F, CubeDeformation.NONE), PartPose.offsetAndRotation(8F, 3F, -2F, 0F, 0F, 0.2618F));
        PartDefinition cube_4 = jaw.addOrReplaceChild("cube_4", CubeListBuilder.create().texOffs(42, 8).addBox(-7F, -1F, -1F, 8F, 1F, 6F, CubeDeformation.NONE), PartPose.offsetAndRotation(7F, 4F, -2F, 0F, 0F, 0.61087F));
        PartDefinition cube_7 = headGroup.addOrReplaceChild("cube_7", CubeListBuilder.create().texOffs(30, 37).addBox(-1F, -4F, -1F, 2F, 4F, 1F, CubeDeformation.NONE), PartPose.offsetAndRotation(3F, -4F, 3F, 0F, 0F, -0.74176F));
        PartDefinition cube_6 = headGroup.addOrReplaceChild("cube_6", CubeListBuilder.create().texOffs(30, 37).addBox(-1F, -4F, -1F, 2F, 4F, 1F, CubeDeformation.NONE), PartPose.offsetAndRotation(3F, -5F, -2F, 0F, 0F, -0.74176F));


        // arm_l
        PartDefinition cube_14 = armLeft.addOrReplaceChild("cube_14", CubeListBuilder.create().texOffs(0, 58).addBox(-7F, -8F, -1F, 8F, 8F, 2F, CubeDeformation.NONE), PartPose.offset(-1F, 5F, 0F));
        PartDefinition cube_16 = armLeft.addOrReplaceChild("cube_16", CubeListBuilder.create().texOffs(40, 54).addBox(-4F, -9F, -1F, 5F, 9F, 5F, CubeDeformation.NONE), PartPose.offsetAndRotation(4F, 7F, 0F, 0F, 0F, -0.87266F));
        PartDefinition cube_18 = armLeft.addOrReplaceChild("cube_18", CubeListBuilder.create().texOffs(42, 0).addBox(-9F, -4F, -1F, 10F, 4F, 4F, CubeDeformation.NONE), PartPose.offsetAndRotation(11F, 8F, 1F, 0F, 0F, -0.43633F));
        PartDefinition cube_20 = armLeft.addOrReplaceChild("cube_20", CubeListBuilder.create().texOffs(42, 15).addBox(-4F, -2F, -1F, 5F, 2F, 4F, CubeDeformation.NONE), PartPose.offsetAndRotation(13F, 8F, 3F, 1.5708F, 0F, 0.5236F));

        // arm_r
        PartDefinition cube_15 = armRight.addOrReplaceChild("cube_15", CubeListBuilder.create().texOffs(0, 58).addBox(-7F, -8F, -1F, 8F, 8F, 2F, CubeDeformation.NONE), PartPose.offset(-1F, 5F, 0F));
        PartDefinition cube_17 = armRight.addOrReplaceChild("cube_17", CubeListBuilder.create().texOffs(40, 54).addBox(-4F, -9F, -1F, 5F, 9F, 5F, CubeDeformation.NONE), PartPose.offsetAndRotation(4F, 7F, -3F, 0F, 0F, -0.87266F));
        PartDefinition cube_19 = armRight.addOrReplaceChild("cube_19", CubeListBuilder.create().texOffs(42, 0).addBox(-9F, -4F, -1F, 10F, 4F, 4F, CubeDeformation.NONE), PartPose.offsetAndRotation(11F, 8F, -3F, 0F, 0F, -0.43633F));
        PartDefinition cube_21 = armRight.addOrReplaceChild("cube_21", CubeListBuilder.create().texOffs(42, 15).addBox(-4F, -2F, -1F, 5F, 2F, 4F, CubeDeformation.NONE), PartPose.offsetAndRotation(14F, 6F, -3F, -1.61443F, 0F, 0.5236F));

        // leg_l
        PartDefinition cube_8 = legLeft.addOrReplaceChild("cube_8", CubeListBuilder.create().texOffs(36, 35).addBox(-6F, -14F, -1F, 7F, 14F, 5F, CubeDeformation.NONE), PartPose.offsetAndRotation(-1F, 8F, -2F, 0F, 0F, 0.9163F));
        PartDefinition cube_10 = legLeft.addOrReplaceChild("cube_10", CubeListBuilder.create().texOffs(24, 54).addBox(-3F, -14F, -1F, 4F, 14F, 4F, CubeDeformation.NONE), PartPose.offsetAndRotation(11F, 16F, -1F, 0F, 0F, -0.87266F));
        PartDefinition cube_12 = legLeft.addOrReplaceChild("cube_12", CubeListBuilder.create().texOffs(60, 35).addBox(-5F, -3F, -1F, 6F, 3F, 4F, CubeDeformation.NONE), PartPose.offset(12F, 20F, -1F));

        // leg_r
        PartDefinition cube_9 = legRight.addOrReplaceChild("cube_9", CubeListBuilder.create().texOffs(36, 35).addBox(-6F, -14F, -1F, 7F, 14F, 5F, CubeDeformation.NONE), PartPose.offsetAndRotation(-2F, 8F, -1F, 0F, 0F, 0.9163F));
        PartDefinition cube_11 = legRight.addOrReplaceChild("cube_11", CubeListBuilder.create().texOffs(24, 54).addBox(-3F, -14F, -1F, 4F, 14F, 4F, CubeDeformation.NONE), PartPose.offsetAndRotation(10F, 14F, -1F, 0F, 0F, -0.87266F));
        PartDefinition cube_13 = legRight.addOrReplaceChild("cube_13", CubeListBuilder.create().texOffs(60, 35).addBox(-5F, -3F, -1F, 6F, 3F, 4F, CubeDeformation.NONE), PartPose.offset(12F, 20F, -1F));

        // tail
        PartDefinition cube_22 = tail.addOrReplaceChild("cube_22", CubeListBuilder.create().texOffs(60, 15).addBox(-8F, -3F, -1F, 9F, 3F, 1F, CubeDeformation.NONE), PartPose.offsetAndRotation(-1F, 1F, 0F, 0F, 0F, -0.3927F));
        PartDefinition cube_24 = tail.addOrReplaceChild("cube_24", CubeListBuilder.create().texOffs(60, 42).addBox(-5F, -3F, -1F, 6F, 3F, 3F, CubeDeformation.NONE), PartPose.offsetAndRotation(-9F, 5F, -1F, 0F, 0F, -0.43633F));
        PartDefinition cube_23 = tail.addOrReplaceChild("cube_23", CubeListBuilder.create().texOffs(60, 48).addBox(-4F, -3F, -1F, 5F, 3F, 3F, CubeDeformation.NONE), PartPose.offsetAndRotation(-12F, 8F, -1F, 0F, 0F, -0.87266F));
        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(WerewolfRenderer.WerewolfRenderState state) {
        super.setupAnim(state);
        // 1.21.11 渲染状态字段：walkAnimationPos / walkAnimationSpeed / ageInTicks
        float limbSwing = state.walkAnimationPos;
        float limbSwingAmount = state.walkAnimationSpeed;
        float ageInTicks = state.ageInTicks;
        // 模型朝 -X，左右为 ±Z：前后摆臂/抬腿/前倾/张嘴/尾摆均绕 Z 轴
        float walk = Mth.cos(limbSwing);
        float amp = Math.min(limbSwingAmount, 1.0F);

        // 1. 走路：双腿交替前后摆动，双臂反相轻摆
        this.legLeft.zRot = walk * 0.55F * amp;
        this.legRight.zRot = -walk * 0.55F * amp;

        // 2. 尾巴持续上下摇摆（走动时幅度加大）
        this.tail.zRot = 0.16F + Mth.sin(ageInTicks * 0.14F) * (0.20F + 0.14F * amp);
        this.tail.yRot = Mth.sin(ageInTicks * 0.09F) * 0.08F;

        // 3. 爪击：肩/大臂/小臂/爪作为一整组协同抬起-下挥-收回（不拆散部件）
        float claw = state.clawProgress;
        float clawAngle = 0.0F;
        if (claw > 0.0F) {
            if (claw < 0.32F) {
                clawAngle = Mth.sin(claw / 0.32F * (float) Math.PI * 0.5F) * 1.20F;
            } else {
                float t = (claw - 0.32F) / 0.68F;
                clawAngle = Mth.cos(t * (float) Math.PI * 0.5F) * 1.20F
                    - Mth.sin(t * (float) Math.PI) * 0.80F;
            }
        }
        this.armLeft.zRot = clawAngle - walk * 0.22F * amp;
        this.armRight.zRot = -clawAngle + walk * 0.22F * amp;
        if (claw > 0.0F) {
            // 仅挥击的那只手臂做整组协同，另一只保持走路轻摆
            if (state.clawLeft) this.armRight.zRot = walk * 0.22F * amp;
            else this.armLeft.zRot = -walk * 0.22F * amp;
        }

        // 4. 撕咬：胸+腰整体前倾，头/下颚/颈/耳整组前探并张嘴闭合
        float bite = state.biteOpen;
        this.upperBody.zRot = bite * 0.52F;
        this.headGroup.zRot = -bite * 0.14F;
        this.jaw.zRot = -bite * 0.68F;
        // 轻微头部跟随朝向（不破坏头组整体联动）
        this.headGroup.yRot += Mth.clamp(state.yRot - state.bodyRot, -45.0F, 45.0F)
            * (float) (Math.PI / 180.0) * 0.25F;
    }
}
