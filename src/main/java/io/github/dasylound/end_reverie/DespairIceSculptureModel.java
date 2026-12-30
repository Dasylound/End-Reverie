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
 * 绝望冰雕模型：同步自桌面 Blockbench「model 绝望冰雕.bbmodel」（6 个 cube、64×64 UV，
 * 由 Blockbench Modded Entity 导出代码整理而来）。贴图 {@code textures/entity/despair_ice_sculpture.png}。
 *
 * <p>导出几何位于模型空间 +Z 一侧，而原版实体渲染把模型空间 -Z 当作实体正前方，
 * 因此根节点 {@code rig} 绕 Y 轴翻转半圈，使正面朝向目标（与多姆卡利虫模型相同处理）。
 * 总高 32 像素（2 格）、臂展 22 像素，足底对齐实体脚底。
 *
 * <p>动画：
 * <ul>
 *   <li>常态：轻微悬浮起伏与上身摇摆；</li>
 *   <li>行走：身体小幅左右摆动、双臂反相前后摆；</li>
 *   <li>攻击（铁傀儡式，10 tick）：双臂上举过头 → 狠狠向前下方砸下并带动上身先仰后俯 →
 *       收势回到常态，最后 2 tick 叠加一记落地闷震（整体下压）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class DespairIceSculptureModel extends EntityModel<DespairIceSculptureRenderer.RenderState> {

    public static final ModelLayerLocation LAYER_LOCATION =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(EndReverie.MODID, "despair_ice_sculpture"), "main");

    /** 模型基准 Y（脚底贴地，与 Blockbench 导出 PartPose.offset(0, 24, 0) 一致） */
    private static final float GROUND_Y = 24.0F;
    /** 双臂完全上举时的 X 旋转角（负值 = 向前上方举起，接近竖直） */
    private static final float ARM_RAISE = -2.15F;

    private final ModelPart rig;
    private final ModelPart head;
    private final ModelPart armLeft;
    private final ModelPart armRight;

    public DespairIceSculptureModel(ModelPart root) {
        super(root);
        this.rig = root.getChild("rig");
        this.head = this.rig.getChild("head");
        this.armLeft = this.rig.getChild("arm_l");
        this.armRight = this.rig.getChild("arm_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // 与 Blockbench 导出代码完全一致的 6 个 cube，按部件拆分以便动画
        PartDefinition rig = partdefinition.addOrReplaceChild("rig", CubeListBuilder.create(),
            PartPose.offset(0.0F, GROUND_Y, 0.0F));

        // 头：导出 box (-7,-32,2, 8,8,2)，绕颈部 (-3,-24,3) 旋转
        rig.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 14).addBox(-4.0F, -8.0F, -1.0F, 8.0F, 8.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-3.0F, -24.0F, 3.0F));
        // 躯干：导出 box (-7,-24,2, 8,12,2)
        rig.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-7.0F, -24.0F, 2.0F, 8.0F, 12.0F, 2.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        // 左臂（+x 侧）：导出 box (1,-24,2, 4,12,2)，肩轴 (3,-24,3)
        rig.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(20, 8).addBox(-2.0F, 0.0F, -1.0F, 4.0F, 12.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(3.0F, -24.0F, 3.0F));
        // 右臂（-x 侧）：导出 box (-11,-24,2, 4,12,2)，肩轴 (-9,-24,3)
        rig.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(20, 8).addBox(-2.0F, 0.0F, -1.0F, 4.0F, 12.0F, 2.0F, CubeDeformation.NONE),
            PartPose.offset(-9.0F, -24.0F, 3.0F));
        // 腿：导出 box (-7,-12,2, 8,6,2)
        rig.addOrReplaceChild("leg", CubeListBuilder.create()
                .texOffs(20, 0).addBox(-7.0F, -12.0F, 2.0F, 8.0F, 6.0F, 2.0F, CubeDeformation.NONE),
            PartPose.ZERO);
        // 脚：导出 box (-6,-6,2, 6,6,2)
        rig.addOrReplaceChild("feet", CubeListBuilder.create()
                .texOffs(20, 22).addBox(-6.0F, -6.0F, 2.0F, 6.0F, 6.0F, 2.0F, CubeDeformation.NONE),
            PartPose.ZERO);

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void setupAnim(DespairIceSculptureRenderer.RenderState state) {
        super.setupAnim(state);

        float age = state.ageInTicks;
        float limb = state.walkAnimationPos;
        float amount = Mth.clamp(state.walkAnimationSpeed, 0.0F, 1.6F);

        // ---------- 常态：轻微悬浮起伏 + 冰雕般僵直的前倾 ----------
        float bob = Mth.sin(age * 0.085F) * 0.7F;
        float idleLean = 0.03F + Mth.sin(age * 0.06F) * 0.012F;
        // ---------- 行走：上身左右摇、双臂反相摆动 ----------
        float step = limb * 0.6662F;
        float rigYaw = Mth.sin(step) * 0.06F * amount;
        float rigRoll = Mth.sin(step) * 0.045F * amount;
        float armSwing = Mth.cos(step) * 0.40F * amount;

        float rigPitch = idleLean;
        float rigY = GROUND_Y + bob + Mth.abs(Mth.sin(step)) * 0.9F * amount;
        float armExtra = 0.0F;
        float slamDip = 0.0F;

        // ---------- 攻击：抬臂 → 下砸 → 收势（铁傀儡式） ----------
        if (state.attackTicks > 0) {
            float p = 1.0F - state.attackTicks / (float) DespairIceSculptureEntity.ATTACK_ANIM_TICKS;
            if (p < 0.45F) {
                // 蓄势：双臂快速举过头顶，上身微微后仰
                float e = easeOutCubic(p / 0.45F);
                armExtra = ARM_RAISE * e;
                rigPitch -= 0.20F * e;
                rigY += 1.2F * e;
            } else if (p < 0.70F) {
                // 砸下：双臂猛然落向前下方，上身前俯并整体压下一截
                float q = (p - 0.45F) / 0.25F;
                float e = easeInQuad(q);
                armExtra = ARM_RAISE * (1.0F - e) + 0.18F * e;
                rigPitch += -0.20F + 0.52F * e;
                rigY += 1.2F * (1.0F - e) - 1.8F * e;
                slamDip = e;
            } else {
                // 收势：从俯身砸地慢慢回正
                float q = (p - 0.70F) / 0.30F;
                float e = 1.0F - easeOutCubic(q);
                armExtra = 0.18F * e;
                rigPitch += 0.32F * e;
                rigY += -1.8F * e;
                slamDip = e;
            }
        }

        this.rig.xRot = rigPitch;
        this.rig.yRot = (float) Math.PI + rigYaw;
        this.rig.zRot = rigRoll;
        this.rig.y = rigY;

        // 手臂：行走摆动 + 攻击抬举；左右臂对称同抬，呼应铁傀儡双拳并砸
        this.armLeft.xRot = armSwing + armExtra;
        this.armRight.xRot = -armSwing + armExtra;
        this.armLeft.zRot = 0.05F + 0.22F * slamDip;
        this.armRight.zRot = -0.05F - 0.22F * slamDip;

        // 头部：跟随视线小幅转向，攻击时先抬头蓄势再随身体低头
        float headYaw = Mth.clamp(Mth.wrapDegrees(state.yRot - state.bodyRot), -50.0F, 50.0F) * Mth.DEG_TO_RAD;
        this.head.yRot = headYaw * 0.55F;
        this.head.xRot = state.xRot * Mth.DEG_TO_RAD * 0.45F - armExtra * 0.10F;
        this.head.zRot = -rigRoll * 0.5F;
    }

    private static float easeOutCubic(float t) {
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }

    private static float easeInQuad(float t) {
        float c = Mth.clamp(t, 0.0F, 1.0F);
        return c * c;
    }
}
