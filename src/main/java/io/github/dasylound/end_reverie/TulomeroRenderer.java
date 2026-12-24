package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 海怪图洛美罗渲染器：使用烘焙自桌面 bbmodel 的 5 倍放大模型 {@link TulomeroModel}。
 */
@OnlyIn(Dist.CLIENT)
public class TulomeroRenderer extends MobRenderer<TulomeroEntity, TulomeroRenderer.TulomeroRenderState, TulomeroModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/tulomero.png");

    public static class TulomeroRenderState extends LivingEntityRenderState {
        /** 触手挥击动画进度 0→1（0 表示未在挥击） */
        public float tentacleStrike;
        /** 被挥起的触手位掩码（1~5 根） */
        public int strikeMask;
        /** 口器张合进度 0→1（咀嚼时脉动、喷墨时全张） */
        public float chewOpen;
        /** 喷射墨汁蓄力/发射进度 0→1 */
        public float inkSpray;
    }

    public TulomeroRenderer(EntityRendererProvider.Context context) {
        super(context, new TulomeroModel(context.bakeLayer(TulomeroModel.LAYER_LOCATION)), 6.0F);
    }

    @Override
    public TulomeroRenderState createRenderState() {
        return new TulomeroRenderState();
    }

    @Override
    public void extractRenderState(TulomeroEntity entity, TulomeroRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.tentacleStrike = entity.getTentacleStrike(partialTick);
        state.strikeMask = entity.getStrikeMask();
        state.chewOpen = entity.getChewOpen(partialTick);
        state.inkSpray = entity.getInkSpray(partialTick);
    }

    @Override
    public Identifier getTextureLocation(TulomeroRenderState state) {
        return TEXTURE;
    }
}
