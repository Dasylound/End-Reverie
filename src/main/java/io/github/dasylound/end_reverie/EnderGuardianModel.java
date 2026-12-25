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
 * 末影守卫模型：宽肩厚甲的健壮体格，约 2.6 格高。
 * 黑红配色贴图见 textures/entity/ender_guardian.png（64×64）。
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

        PartDefinition bbMain = root.addOrReplaceChild("bb_main",
            CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

        // 宽厚胸甲（14×16×8），肩部两侧各加一块厚肩甲
        PartDefinition body = bbMain.addOrReplaceChild("body",
            CubeListBuilder.create()
                .texOffs(0, 20).addBox(-7.0F, -16.0F, -4.0F, 14.0F, 16.0F, 8.0F, CubeDeformation.NONE)
                // 胸前红色核心
                .texOffs(0, 44).addBox(-2.0F, -9.0F, 4.0F, 4.0F, 4.0F, 1.0F, CubeDeformation.NONE)
                // 左右厚肩甲
                .texOffs(32, 0).addBox(-13.0F, -15.0F, -4.5F, 6.0F, 5.0F, 9.0F, CubeDeformation.NONE)
                .texOffs(32, 0).addBox(7.0F, -15.0F, -4.5F, 6.0F, 5.0F, 9.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -16.0F, 0.0F));

        // 头盔：黑底 + 红色眼缝与额纹
        body.addOrReplaceChild("head",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5.0F, -9.0F, -5.0F, 10.0F, 9.0F, 10.0F, CubeDeformation.NONE)
                .texOffs(0, 44).addBox(-3.5F, -5.5F, 5.0F, 2.0F, 1.5F, 0.5F, CubeDeformation.NONE)
                .texOffs(0, 44).addBox(1.5F, -5.5F, 5.0F, 2.0F, 1.5F, 0.5F, CubeDeformation.NONE),
            PartPose.offset(0.0F, -16.0F, 0.0F));

        CubeListBuilder armCubes = CubeListBuilder.create()
            .texOffs(32, 16).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 14.0F, 5.0F, CubeDeformation.NONE);
        body.addOrReplaceChild("right_arm", armCubes, PartPose.offset(-10.0F, -14.0F, 0.0F));
        body.addOrReplaceChild("left_arm", armCubes, PartPose.offset(10.0F, -14.0F, 0.0F));

        CubeListBuilder legCubes = CubeListBuilder.create()
            .texOffs(32, 36).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 16.0F, 5.0F, CubeDeformation.NONE);
        bbMain.addOrReplaceChild("right_leg", legCubes, PartPose.offset(-3.5F, -16.0F, 0.0F));
        bbMain.addOrReplaceChild("left_leg", legCubes, PartPose.offset(3.5F, -16.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(EnderGuardianRenderState state) {
        super.setupAnim(state);
        float deg = (float) (Math.PI / 180.0F);
        this.head.yRot = state.yRot * deg;
        this.head.xRot = state.xRot * deg;

        float pos = state.walkAnimationPos;
        float speed = state.walkAnimationSpeed;
        this.rightArm.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.3F * speed * 0.5F;
        this.leftArm.xRot = Mth.cos(pos * 0.6662F) * 1.3F * speed * 0.5F;
        this.rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.2F * speed * 0.5F;
        this.leftLeg.xRot = Mth.cos(pos * 0.6662F + (float) Math.PI) * 1.2F * speed * 0.5F;

        if (state.attackTime > 0.0F) {
            float lift = Mth.sin(state.attackTime * (float) Math.PI);
            this.rightArm.xRot = -1.8F * lift;
            this.leftArm.xRot = -1.8F * lift;
        }
    }
}
