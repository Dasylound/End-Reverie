package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 多姆卡利虫渲染器：使用正式模型 {@link DomkaliWormModel}。
 * 普通变种贴图 {@code textures/entity/domkali_worm.png}，沼泽生成的绿色表皮变种使用
 * {@code textures/entity/domkali_worm_swamp.png}。
 */
@OnlyIn(Dist.CLIENT)
public class DomkaliWormRenderer
    extends MobRenderer<DomkaliWormEntity, DomkaliWormRenderer.DomkaliWormRenderState, DomkaliWormModel> {

    private static final Identifier TEXTURE_NORMAL =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/domkali_worm.png");
    private static final Identifier TEXTURE_SWAMP =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/domkali_worm_swamp.png");

    public static class DomkaliWormRenderState extends LivingEntityRenderState {
        /** 与实体同步的动作状态（钻地 / 出土 / 钳制等） */
        public int wormState;
        /** 当前动作已进行的刻数 */
        public int actionTicks;
        /** 是否为沼泽绿色表皮变种 */
        public boolean swamp;
    }

    public DomkaliWormRenderer(EntityRendererProvider.Context context) {
        super(context, new DomkaliWormModel(context.bakeLayer(DomkaliWormModel.LAYER_LOCATION)), 1.0F);
    }

    @Override
    public DomkaliWormRenderState createRenderState() {
        return new DomkaliWormRenderState();
    }

    @Override
    public void extractRenderState(DomkaliWormEntity entity, DomkaliWormRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.wormState = entity.getWormState();
        state.actionTicks = entity.getActionTicks();
        state.swamp = entity.isSwampVariant();
    }

    @Override
    public Identifier getTextureLocation(DomkaliWormRenderState state) {
        return state.swamp ? TEXTURE_SWAMP : TEXTURE_NORMAL;
    }
}
