package io.github.dasylound.end_reverie;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 狂暴末影人模型：骨架与图层一字未改（仍是 ModelLayers.ENDERMAN）。
 *
 * 原版 EndermanModel.setupAnim 会把四肢 xRot 乘 0.5 并钳制到 ±0.4，
 * 于是摆手攻击几乎看不见。这里在 super 之后强制补一段铁傀儡式双臂抡起，
 * 既有明显攻击动作，又不碰 isCreepy 张嘴状态与原版行走/举方块动画。
 */
@OnlyIn(Dist.CLIENT)
public class FrenziedEndermanModel extends EndermanModel<EndermanRenderState> {

    public FrenziedEndermanModel(ModelPart root) {
        super(root);
    }

    @Override
    public void setupAnim(EndermanRenderState state) {
        super.setupAnim(state);
        float swing = state.attackTime;
        if (swing > 0.0F) {
            float lift = Mth.sin(swing * (float) Math.PI);
            this.rightArm.xRot = -2.0F * lift;
            this.leftArm.xRot = -2.0F * lift;
            this.rightArm.zRot = -0.15F * lift;
            this.leftArm.zRot = 0.15F * lift;
            this.body.yRot = Mth.sin(swing * (float) (Math.PI * 2)) * 0.12F;
        }
    }
}
