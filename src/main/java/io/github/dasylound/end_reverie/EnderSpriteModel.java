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
 * 末影精灵模型：按用户 Blockbench 导出的 {@code model 末影精灵.bbmodel} 1:1 复刻
 * （32×32 贴图，9 个方块：6×6×6 的头、一对短触角与三对展开的翼片）。
 *
 * <p>贴图 {@code textures/entity/ender_sprite.png}（32×32）。模型自身为静态展翼姿势，
 * 这里只叠加整体悬浮起伏与轻微摆动，让它在空中飘着。
 */
@OnlyIn(Dist.CLIENT)
public class EnderSpriteModel extends EntityModel<LivingEntityRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ender_sprite"), "main");

    private final ModelPart bbMain;

    public EnderSpriteModel(ModelPart root) {
        super(root);
        this.bbMain = root.getChild("bb_main");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition bb_main = partdefinition.addOrReplaceChild("bb_main", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2.0F, -11.0F, -3.0F, 6.0F, 6.0F, 6.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 24.0F, 0.0F));

        bb_main.addOrReplaceChild("cube_r1", CubeListBuilder.create()
                .texOffs(1, 16).addBox(-3.0F, -2.0F, -1.0F, 4.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-3.0F, -5.0F, 1.0F, 0.0F, 0.0F, 0.5236F));
        bb_main.addOrReplaceChild("cube_r2", CubeListBuilder.create()
                .texOffs(1, 16).addBox(-3.0F, -2.0F, -1.0F, 4.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(7.0F, -6.0F, 1.0F, 0.0F, 0.0F, -0.5236F));
        bb_main.addOrReplaceChild("cube_r3", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-4.0F, -4.0F, -1.0F, 5.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(10.0F, -5.0F, 1.0F, 0.0F, 0.0F, 0.3491F));
        bb_main.addOrReplaceChild("cube_r4", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-4.0F, -4.0F, -1.0F, 5.0F, 4.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-5.0F, -6.0F, 1.0F, 0.0F, 0.0F, -0.3491F));
        bb_main.addOrReplaceChild("cube_r5", CubeListBuilder.create()
                .texOffs(12, 16).addBox(-4.0F, -2.0F, -1.0F, 5.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-6.0F, -9.0F, 1.0F, 0.0F, 0.0F, -0.4363F));
        bb_main.addOrReplaceChild("cube_r6", CubeListBuilder.create()
                .texOffs(12, 16).addBox(-4.0F, -2.0F, -1.0F, 5.0F, 2.0F, 1.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(11.0F, -8.0F, 1.0F, 0.0F, 0.0F, 0.4363F));
        bb_main.addOrReplaceChild("cube_r7", CubeListBuilder.create()
                .texOffs(0, 12).addBox(-5.0F, -2.0F, -1.0F, 6.0F, 2.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(8.0F, -9.0F, 0.0F, 0.0F, 0.0F, -0.48F));
        bb_main.addOrReplaceChild("cube_r8", CubeListBuilder.create()
                .texOffs(0, 12).addBox(-5.0F, -2.0F, -1.0F, 6.0F, 2.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offsetAndRotation(-2.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.48F));

        return LayerDefinition.create(meshdefinition, 32, 32);
    }

    @Override
    public void setupAnim(LivingEntityRenderState state) {
        super.setupAnim(state);
        float age = state.ageInTicks;
        // 整体悬浮起伏 + 轻微左右/前后摇摆（单位为模型像素，按 1/16 格缩放）
        this.bbMain.y = Mth.sin(age * 0.12F) * 1.25F + 1.0F;
        this.bbMain.zRot = Mth.sin(age * 0.075F) * 0.07F;
        this.bbMain.xRot = Mth.cos(age * 0.09F) * 0.05F;
    }
}
