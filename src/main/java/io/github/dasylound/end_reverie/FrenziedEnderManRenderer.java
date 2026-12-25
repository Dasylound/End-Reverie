package io.github.dasylound.end_reverie;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.enderman.EndermanModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.CarriedBlockLayer;
import net.minecraft.client.renderer.entity.state.EndermanRenderState;
import net.minecraft.resources.Identifier;

/**
 * 狂暴末影人渲染器：复用原版 {@code ModelLayers.ENDERMAN} 骨架（一字未改），
 * 身体贴图用原版 enderman.png 的副本，眼睛层换成红色。
 *
 * 关键：extractRenderState 里把 isCreepy 恒置为 true。原版 EndermanModel.setupAnim
 * 在该状态下把 head 上移 5、hat 下移 5，视觉上就是「嘴巴张开」的样子，
 * 因此狂暴末影人的嘴永远不闭合。实体的 isCreepy 数据、音效与 AI 均未改动；
 * 也没有复写 getRenderOffset，避免带出发怒抖动等多余特效。
 */
public class FrenziedEnderManRenderer extends MobRenderer<FrenziedEnderManEntity, EndermanRenderState, EndermanModel<EndermanRenderState>> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/frenzied_enderman.png");

    public FrenziedEnderManRenderer(EntityRendererProvider.Context context) {
        // 实例换成带抬手攻击动画的子类，泛型仍保持原版 EndermanModel 以兼容各渲染层
        super(context, new FrenziedEndermanModel(context.bakeLayer(ModelLayers.ENDERMAN)), 0.5F);
        this.addLayer(new FrenziedEnderEyesLayer(this));
        this.addLayer(new CarriedBlockLayer(this));
    }

    @Override
    public Identifier getTextureLocation(EndermanRenderState state) {
        return TEXTURE;
    }

    @Override
    public EndermanRenderState createRenderState() {
        return new EndermanRenderState();
    }

    @Override
    public void extractRenderState(FrenziedEnderManEntity entity, EndermanRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTick, this.itemModelResolver);
        state.isCreepy = true;
        state.carriedBlock = entity.getCarriedBlock();
    }
}
