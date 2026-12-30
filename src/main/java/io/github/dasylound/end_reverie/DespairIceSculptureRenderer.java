package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 绝望冰雕渲染器：自定义模型 {@link DespairIceSculptureModel} + 贴图 {@code textures/entity/despair_ice_sculpture.png}。 */
@OnlyIn(Dist.CLIENT)
public class DespairIceSculptureRenderer
    extends MobRenderer<DespairIceSculptureEntity, DespairIceSculptureRenderer.RenderState, DespairIceSculptureModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/despair_ice_sculpture.png");

    public static class RenderState extends LivingEntityRenderState {
        /** 攻击动画剩余 tick（0 = 未攻击） */
        public int attackTicks;
    }

    public DespairIceSculptureRenderer(EntityRendererProvider.Context context) {
        super(context, new DespairIceSculptureModel(context.bakeLayer(DespairIceSculptureModel.LAYER_LOCATION)), 0.7F);
    }

    @Override
    public RenderState createRenderState() {
        return new RenderState();
    }

    @Override
    public void extractRenderState(DespairIceSculptureEntity entity, RenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.attackTicks = entity.getAttackAnimationTicks();
    }

    @Override
    public Identifier getTextureLocation(RenderState state) {
        return TEXTURE;
    }
}
