package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * 高级吸血鬼独立配饰渲染层：披风 + 法杖。
 * 配饰模型与主体共享同一 HumanoidRenderState，每次 submit 用相同 state 调用
 * setupAnim，因此走路摆臂、蓄力抬手、挥击等动画与主体完全同步，无需手动同步骨骼。
 */
public class VampireAccessoriesLayer extends RenderLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {

    private final VampireAccessoriesModel.Cape cape;
    private final VampireAccessoriesModel.Staff staff;

    public VampireAccessoriesLayer(
        RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> parent,
        EntityModelSet modelSet) {
        super(parent);
        this.cape = new VampireAccessoriesModel.Cape(modelSet.bakeLayer(VampireAccessoriesModel.CAPE_LAYER));
        this.staff = new VampireAccessoriesModel.Staff(modelSet.bakeLayer(VampireAccessoriesModel.STAFF_LAYER));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       HumanoidRenderState state, float limbSwing, float limbSwingAmount) {
        this.cape.setupAnim(state);
        collector.submitModel(this.cape, state, poseStack,
            RenderTypes.entityCutoutNoCull(VampireAccessoriesModel.TEXTURE_CAPE),
            packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor, null);

        this.staff.setupAnim(state);
        collector.submitModel(this.staff, state, poseStack,
            RenderTypes.entityCutoutNoCull(VampireAccessoriesModel.TEXTURE_STAFF),
            packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
    }
}
