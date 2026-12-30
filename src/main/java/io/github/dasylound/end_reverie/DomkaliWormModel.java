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
 * 多姆卡利虫正式模型：同步自桌面 Blockbench「model 多姆卡利虫.bbmodel」（15 个 cube、32×32 UV，
 * 由 Blockbench Modded Entity 导出代码整理而来）。贴图 {@code textures/entity/domkali_worm.png}，
 * 沼泽群落变种使用 {@code domkali_worm_swamp.png}（绿色表皮）。
 *
 * <p>动画由 {@link DomkaliWormRenderer.DomkaliWormRenderState} 的同步状态与动作刻数驱动：
 * <ul>
 *   <li>常态：整体轻微摇摆、上下起伏；</li>
 *   <li>口器钳制（STATE_GRAB）：身体前倾并做出撕咬点头；</li>
 *   <li>钻地 / 驯服沉入：整体沉入地面（不破坏方块）；破土：从地下升起。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class DomkaliWormModel extends EntityModel<DomkaliWormRenderer.DomkaliWormRenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "domkali_worm"), "main");

    /** 整体尺寸放大 1.5 倍（与 1.5×3.375 的碰撞箱匹配） */
    private static final float MODEL_SCALE = 1.5F;
    /**
     * 模型基准高度（模型空间像素；此坐标系 Y 越大越靠下，24 = 贴地，scale 1.5 以该点为轴缩放）。
     * 底部甲壳块相对基准为 -6~-2 像素，放大 1.5 倍后相对基准为 -9~-3 像素；
     * 基准设为 30 时它落在 21~27 像素（地面为 24），上下各 3 像素，正好半埋进地里。
     */
    private static final float GROUND_Y = 30.0F;
    /** 放大后模型高度约 54 像素（3.375 格），沉入 / 出土时按此位移以完全藏入地下 */
    private static final float SINK_DISTANCE = 60.0F;
    /**
     * 模型朝向修正：Blockbench 导出的几何头部朝模型空间 +Z，而原版实体渲染会把模型整体绕 Y 转 180°
     * （模型空间 -Z 才是实体正前方），因此这里绕 Y 轴转半圈，让头/口钳真正朝向目标而不是背对。
     */
    private static final float MODEL_YAW_FLIP = (float) Math.PI;

    private final ModelPart body;

    public DomkaliWormModel(ModelPart root) {
        super(root);
        this.body = root.getChild("bb_main");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition bb_main = partdefinition.addOrReplaceChild("bb_main",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -6.0F, 1.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)),
            PartPose.offset(0.0F, 24.0F, 0.0F));

        bb_main.addOrReplaceChild("cube_r1", CubeListBuilder.create()
                .texOffs(-1, 0).addBox(0.0F, -7.0F, -1.0F, 1.0F, 7.0F, 0.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(1.0F, -35.0F, 6.0F, 1.2654F, 0.0F, 0.1309F));
        bb_main.addOrReplaceChild("cube_r2", CubeListBuilder.create()
                .texOffs(-1, 0).addBox(0.0F, -7.0F, -1.0F, 1.0F, 7.0F, 0.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(-4.0F, -35.0F, 6.0F, 1.2654F, 0.0F, -0.1309F));
        bb_main.addOrReplaceChild("cube_r3", CubeListBuilder.create()
                .texOffs(-1, 0).addBox(0.0F, -7.0F, -1.0F, 1.0F, 7.0F, 0.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(-3.0F, -30.0F, 10.0F, 0.6545F, 0.0F, -0.0873F));
        bb_main.addOrReplaceChild("cube_r4", CubeListBuilder.create()
                .texOffs(-1, 0).addBox(0.0F, -7.0F, -1.0F, 1.0F, 7.0F, 0.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(0.0F, -30.0F, 10.0F, 0.6545F, 0.0F, 0.0873F));
        bb_main.addOrReplaceChild("cube_r5", CubeListBuilder.create()
                .texOffs(8, 17).addBox(1.0F, -1.0F, -1.0F, 0.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(1.0F, -25.0F, 9.0F, -0.7418F, -0.3054F, -0.0873F));
        bb_main.addOrReplaceChild("cube_r6", CubeListBuilder.create()
                .texOffs(8, 17).addBox(1.0F, -1.0F, -1.0F, 0.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(-5.0F, -26.0F, 10.0F, -0.7418F, 0.3054F, 0.0873F));
        bb_main.addOrReplaceChild("cube_r7", CubeListBuilder.create()
                .texOffs(0, 17).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 3.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(-4.0F, -28.0F, 10.0F, 2.4435F, 0.2182F, 0.0F));
        bb_main.addOrReplaceChild("cube_r8", CubeListBuilder.create()
                .texOffs(0, 17).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 3.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(1.0F, -27.0F, 9.0F, 2.4435F, -0.2182F, 0.0F));
        bb_main.addOrReplaceChild("cube_r9", CubeListBuilder.create()
                .texOffs(0, 10).addBox(-5.0F, -3.0F, -1.0F, 6.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(1.0F, -28.0F, 5.0F, -0.48F, 0.0F, 0.0F));
        bb_main.addOrReplaceChild("cube_r10", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -4.0F, -1.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(0.0F, -31.0F, 3.0F, -3.0107F, 0.0F, 0.0F));
        bb_main.addOrReplaceChild("cube_r11", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -4.0F, -1.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(0.0F, -27.0F, -2.0F, -2.618F, 0.0F, 0.0F));
        bb_main.addOrReplaceChild("cube_r12", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -4.0F, -1.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(0.0F, -21.0F, -5.0F, -2.0508F, 0.0F, 0.0F));
        bb_main.addOrReplaceChild("cube_r13", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -4.0F, -1.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(0.0F, -13.0F, -6.0F, -0.9599F, 0.0F, 0.0F));
        bb_main.addOrReplaceChild("cube_r14", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -4.0F, -1.0F, 4.0F, 4.0F, 6.0F, new CubeDeformation(0.0F)),
            PartPose.offsetAndRotation(0.0F, -6.0F, -3.0F, -0.3927F, 0.0F, 0.0F));

        return LayerDefinition.create(meshdefinition, 32, 32);
    }

    @Override
    public void setupAnim(DomkaliWormRenderer.DomkaliWormRenderState state) {
        super.setupAnim(state);
        this.body.resetPose();

        float age = state.ageInTicks;
        int action = state.wormState;
        int ticks = state.actionTicks;

        float yawSway = Mth.sin(age * 0.11F) * 0.10F;
        float rollSway = Mth.sin(age * 0.13F + 0.7F) * 0.05F;
        float pitch = Mth.sin(age * 0.09F) * 0.03F;
        float bob = Mth.sin(age * 0.16F) * 0.5F;
        float sink = 0.0F;

        if (action == DomkaliWormEntity.STATE_BURROW_DIG) {
            // 钻地：原地沉入地下（此阶段不破坏方块）
            float progress = Mth.clamp(ticks / 12.0F, 0.0F, 1.0F);
            sink = progress * SINK_DISTANCE;
        } else if (action == DomkaliWormEntity.STATE_TAME_BURY) {
            float progress = Mth.clamp(ticks / 16.0F, 0.0F, 1.0F);
            sink = progress * SINK_DISTANCE;
        } else if (action == DomkaliWormEntity.STATE_EMERGING) {
            // 破土：从地下升起
            float progress = Mth.clamp(ticks / 10.0F, 0.0F, 1.0F);
            sink = (1.0F - progress) * SINK_DISTANCE;
            yawSway = 0.0F;
            rollSway = 0.0F;
            pitch = 0.06F;
            bob = 0.0F;
        } else if (action == DomkaliWormEntity.STATE_GRAB) {
            // 口器钳制：身体前倾，撕咬时刻点头
            pitch = 0.24F + Mth.sin(age * 0.5F) * 0.05F;
            if (ticks >= 24 && ticks <= 30) {
                pitch += 0.18F * Mth.sin((ticks - 24) / 6.0F * (float) Math.PI);
            }
            bob = 0.0F;
        }

        this.body.y = GROUND_Y + bob + sink;
        this.body.yRot = MODEL_YAW_FLIP + yawSway;
        this.body.zRot = rollSway;
        this.body.xRot = pitch;
        this.body.xScale = MODEL_SCALE;
        this.body.yScale = MODEL_SCALE;
        this.body.zScale = MODEL_SCALE;
    }
}
