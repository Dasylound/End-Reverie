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
 * 末影守门人模型：几何与 UV 完全照搬 Blockbench 导出的 14 个 cube，
 * 但拆成可独立旋转的部件（body / head / 双臂 / 双腿），才能播放攻击与踩地动画。
 *
 * 层级：root → bb_main(1.42 倍缩放，脚底 y=24) → body → head / 双臂，
 *       bb_main → 双腿。整体 45px → 64px = 4 格高；受击框另收紧为 1.0×3.4。
 */
@OnlyIn(Dist.CLIENT)
public class EndPortalGuardianModel extends EntityModel<GuardianRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "end_portal_guardian"), "main");

    /** 45px 模型放大到 64px = 4 格高 */
    private static final float SCALE = 1.42F;
    /** 与实体端 SLAM_TICKS 时长一致（tick） */
    public static final float SLAM_DURATION = 14.0F;

    private final ModelPart bbMain;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public EndPortalGuardianModel(ModelPart root) {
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
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition bbMain = partdefinition.addOrReplaceChild("bb_main",
            CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F).withScale(SCALE));

        // 躯干绕髋部旋转；上半身（头 + 双臂）作为子部件跟着一起前倾
        PartDefinition body = bbMain.addOrReplaceChild("body",
            CubeListBuilder.create()
                .texOffs(0, 13).addBox(-7.0F, -9.0F, 0.0F, 8.0F, 9.0F, 6.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -26.0F, 0.0F));

        body.addOrReplaceChild("head",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-7.0F, -10.0F, -1.0F, 8.0F, 5.0F, 8.0F, CubeDeformation.NONE)
                .texOffs(0, 28).addBox(-7.0F, -2.0F, -1.0F, 8.0F, 2.0F, 8.0F, CubeDeformation.NONE)
                .texOffs(28, 13).addBox(1.0F, -5.0F, 4.0F, 0.0F, 3.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(28, 13).addBox(-7.0F, -5.0F, 4.0F, 0.0F, 3.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(32, 28).addBox(-7.0F, -5.0F, 6.0F, 8.0F, 3.0F, 0.0F, CubeDeformation.NONE)
                .texOffs(28, 18).addBox(-7.0F, -4.0F, 0.0F, 0.0F, 2.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(28, 18).addBox(1.0F, -4.0F, 0.0F, 0.0F, 2.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(28, 22).addBox(-2.0F, -6.0F, -1.0F, 2.0F, 2.0F, 0.0F, CubeDeformation.NONE)
                .texOffs(28, 22).addBox(-6.0F, -6.0F, -1.0F, 2.0F, 2.0F, 0.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -9.0F, 0.0F));

        CubeListBuilder armCubes = CubeListBuilder.create()
            .texOffs(32, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 24.0F, 2.0F, CubeDeformation.NONE);
        body.addOrReplaceChild("right_arm", armCubes, PartPose.offset(-8.0F, -10.0F, 3.0F));
        body.addOrReplaceChild("left_arm", armCubes, PartPose.offset(2.0F, -10.0F, 3.0F));

        CubeListBuilder legCubes = CubeListBuilder.create()
            .texOffs(32, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 26.0F, 2.0F, CubeDeformation.NONE);
        bbMain.addOrReplaceChild("right_leg", legCubes, PartPose.offset(-5.0F, -26.0F, 3.0F));
        bbMain.addOrReplaceChild("left_leg", legCubes, PartPose.offset(-1.0F, -26.0F, 3.0F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(GuardianRenderState state) {
        super.setupAnim(state);
        float deg = (float) (Math.PI / 180.0);
        this.head.yRot = state.yRot * deg;
        this.head.xRot = state.xRot * deg;

        // 行走摆动（与原版 HumanoidModel 同频，幅度略小，四格高的大家伙稳重些）
        float pos = state.walkAnimationPos;
        float speed = state.walkAnimationSpeed;
        this.rightArm.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.5F * speed * 0.5F;
        this.leftArm.xRot = Mth.cos(pos * 0.6662F) * 1.5F * speed * 0.5F;
        this.rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed * 0.5F;
        this.leftLeg.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.4F * speed * 0.5F;

        // 铁傀儡式攻击：双臂同时抡起
        float swing = state.attackTime;
        if (swing > 0.0F) {
            float lift = Mth.sin(swing * (float) Math.PI);
            this.rightArm.xRot = -2.0F * lift;
            this.leftArm.xRot = -2.0F * lift;
            this.body.yRot = Mth.sin(swing * (float) (Math.PI * 2)) * 0.12F;
        }

        // 踩地：左腿前迈 → 猛砸 → 收势，身体随之前倾并下沉
        if (state.slamTicks > 0.0F) {
            float p = 1.0F - Mth.clamp(state.slamTicks / SLAM_DURATION, 0.0F, 1.0F);
            float legRot;
            float lean;
            float dip;
            if (p < 0.45F) {                       // 抬起左腿往前迈
                float k = p / 0.45F;
                legRot = -1.15F * Mth.sin(k * (float) (Math.PI / 2));
                lean = -0.10F * k;
                dip = 0.0F;
            } else if (p < 0.60F) {               // 用力一踩
                float k = (p - 0.45F) / 0.15F;
                legRot = Mth.lerp(k, -1.15F, 0.55F);
                lean = Mth.lerp(k, -0.10F, 0.28F);
                dip = 2.0F * k;
            } else {                              // 收势
                float k = (p - 0.60F) / 0.40F;
                legRot = Mth.lerp(k, 0.55F, 0.0F);
                lean = Mth.lerp(k, 0.28F, 0.0F);
                dip = Mth.lerp(k, 2.0F, 0.0F);
            }
            this.leftLeg.xRot = legRot;
            this.rightLeg.xRot = 0.18F * Mth.sin(p * (float) Math.PI);
            this.body.xRot = lean;
            this.bbMain.y = 24.0F + dip;
            this.rightArm.xRot = -0.55F * Mth.sin(p * (float) Math.PI);
            this.leftArm.xRot = -0.55F * Mth.sin(p * (float) Math.PI);
        }
    }
}
