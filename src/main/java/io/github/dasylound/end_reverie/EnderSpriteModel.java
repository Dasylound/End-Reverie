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
 * 末影精灵模型：Q 版小体型末影生物（头 8 格、身 6 格、短手脚，头顶一对小角，背后一对小翼），
 * 贴图 {@code textures/entity/ender_sprite.png}（64×64，UV 布局见下方 createBodyLayer）。
 *
 * <p>模型坐标系与 HumanoidModel 一致：脚底在 y=24，向上 y 递减；
 * 模型总高 18 模型像素（1.125 格），与 0.6×1.0 的碰撞箱基本吻合。
 *
 * <p>UV 布局（64×64）：
 * <pre>
 *   head      8×8×8  texOffs(0, 0)    → 占 x0..31,  y0..15
 *   horn       2×3×2  texOffs(32, 0)   → 占 x32..39, y0..4   （左右共用 + mirror）
 *   wing       5×4×1  texOffs(40, 0)   → 占 x40..51, y0..4   （左右共用）
 *   body       6×6×4  texOffs(16, 16)  → 占 x16..35, y16..25
 *   arm        2×5×2  texOffs(40, 16)  → 占 x40..47, y16..22 （左右共用 + mirror）
 *   leg        2×4×2  texOffs(0, 16)   → 占 x0..7,   y16..21 （左右共用 + mirror）
 * </pre>
 */
@OnlyIn(Dist.CLIENT)
public class EnderSpriteModel extends EntityModel<LivingEntityRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ender_sprite"), "main");

    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart wingRight;
    private final ModelPart wingLeft;

    public EnderSpriteModel(ModelPart root) {
        super(root);
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        this.wingRight = this.body.getChild("wing_right");
        this.wingLeft = this.body.getChild("wing_left");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // 头：8×8×8，脖子在 y=14（头占 y6..14）
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 14.0F, 0.0F));
        // 头顶一对小角（左右共用 UV，左侧镜像）
        head.addOrReplaceChild("horn_right", CubeListBuilder.create()
                .texOffs(32, 0).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-2.5F, -8.0F, 0.0F));
        head.addOrReplaceChild("horn_left", CubeListBuilder.create().mirror()
                .texOffs(32, 0).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(2.5F, -8.0F, 0.0F));

        // 身体：6×6×4，占 y14..20
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(16, 16).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 6.0F, 4.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 14.0F, 0.0F));
        // 背后一对小翼，挂在身体背面
        body.addOrReplaceChild("wing_right", CubeListBuilder.create()
                .texOffs(40, 0).addBox(-5.0F, -4.0F, 0.0F, 5.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 2.0F, 2.0F));
        body.addOrReplaceChild("wing_left", CubeListBuilder.create().mirror()
                .texOffs(40, 0).addBox(0.0F, -4.0F, 0.0F, 5.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 2.0F, 2.0F));

        // 细短手臂：2×5×2，肩在 y=15，垂到 y=20（左右共用 UV）
        root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(40, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-4.0F, 15.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror()
                .texOffs(40, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(4.0F, 15.0F, 0.0F));
        // 短腿：2×4×2，占 y20..24（脚底 y=24 对齐实体脚底）
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-1.5F, 20.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror()
                .texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(1.5F, 20.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(LivingEntityRenderState state) {
        super.setupAnim(state);
        float swing = state.walkAnimationPos * 0.6662F;
        float speed = state.walkAnimationSpeed;

        this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
        this.head.xRot = state.xRot * Mth.DEG_TO_RAD;

        // 短腿小碎步 + 手臂自然摆动
        this.rightLeg.xRot = Mth.cos(swing) * 1.2F * speed;
        this.leftLeg.xRot = Mth.cos(swing + (float) Math.PI) * 1.2F * speed;
        this.rightArm.xRot = Mth.cos(swing + (float) Math.PI) * 0.9F * speed;
        this.leftArm.xRot = Mth.cos(swing) * 0.9F * speed;
        // 手臂微微外张
        this.rightArm.zRot = 0.14F;
        this.leftArm.zRot = -0.14F;

        // 背后小翼低频扑扇；飞行/水下姿态摆得快一点
        float wingSpeed = state.isInWater ? 0.75F : 0.35F;
        float flap = Mth.sin(state.ageInTicks * wingSpeed) * 0.28F;
        this.wingRight.zRot = flap;
        this.wingLeft.zRot = -flap;
    }
}
