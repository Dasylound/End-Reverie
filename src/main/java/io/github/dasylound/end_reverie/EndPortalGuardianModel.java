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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 末影守门人模型：同步自用户提供的 Blockbench「model末地守卫者.bbmodel」
 * （14 个 cube、64×64 UV、唯一使用贴图 #9），几何与 uv 完全照搬导出的 Java 类。
 *
 * 适配 1.21.11 渲染状态架构：EntityModel&lt;LivingEntityRenderState&gt; + Identifier，
 * 无 setupAnim 动画（原导出类也是空实现）。
 *
 * 四格高：bb_main 使用 1.42 倍缩放（45 像素 → 64 像素 = 4 格）。
 * 1.21.11 模型局部 y=+24 对应实体脚底，缩放后足底仍在 22.6≈24，
 * 顶端约 -40，即从脚底往上 64 像素，与 2.0×4.0 碰撞箱对齐。
 */
@OnlyIn(Dist.CLIENT)
public class EndPortalGuardianModel extends EntityModel<LivingEntityRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "end_portal_guardian"), "main");

    /** 45px 模型放大到 64px = 4 格高 */
    private static final float SCALE = 1.42F;

    public EndPortalGuardianModel(ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition bb_main = partdefinition.addOrReplaceChild("bb_main",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-7.0F, -45.0F, -1.0F, 8.0F, 5.0F, 8.0F, CubeDeformation.NONE)
                .texOffs(0, 28).addBox(-7.0F, -37.0F, -1.0F, 8.0F, 2.0F, 8.0F, CubeDeformation.NONE)
                .texOffs(28, 13).addBox(1.0F, -40.0F, 4.0F, 0.0F, 3.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(28, 13).addBox(-7.0F, -40.0F, 4.0F, 0.0F, 3.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(32, 28).addBox(-7.0F, -40.0F, 6.0F, 8.0F, 3.0F, 0.0F, CubeDeformation.NONE)
                .texOffs(28, 18).addBox(-7.0F, -39.0F, 0.0F, 0.0F, 2.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(28, 18).addBox(1.0F, -39.0F, 0.0F, 0.0F, 2.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(28, 22).addBox(-2.0F, -41.0F, -1.0F, 2.0F, 2.0F, 0.0F, CubeDeformation.NONE)
                .texOffs(28, 22).addBox(-6.0F, -41.0F, -1.0F, 2.0F, 2.0F, 0.0F, CubeDeformation.NONE)
                .texOffs(0, 13).addBox(-7.0F, -35.0F, 0.0F, 8.0F, 9.0F, 6.0F, CubeDeformation.NONE)
                .texOffs(32, 0).addBox(-6.0F, -26.0F, 2.0F, 2.0F, 26.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(32, 0).addBox(-2.0F, -26.0F, 2.0F, 2.0F, 26.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(32, 0).addBox(-9.0F, -36.0F, 2.0F, 2.0F, 24.0F, 2.0F, CubeDeformation.NONE)
                .texOffs(32, 0).addBox(1.0F, -36.0F, 2.0F, 2.0F, 24.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(0.0F, 24.0F, 0.0F).withScale(SCALE));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }
}
