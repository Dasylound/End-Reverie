package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 狼人渲染器：使用烘焙自桌面「model 狼人.bbmodel」的独立模型 {@link WerewolfModel}，
 * 贴图为 bbmodel 内嵌精细贴图（128×128），由 {@link WerewolfEntity} 同步的撕咬/爪击进度驱动动画。
 */
@OnlyIn(Dist.CLIENT)
public class WerewolfRenderer extends MobRenderer<WerewolfEntity, WerewolfRenderer.WerewolfRenderState, WerewolfModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/werewolf.png");

    public static class WerewolfRenderState extends LivingEntityRenderState {
        /** 撕咬张嘴闭合进度 0→1→0（驱动胸腰前倾 + 头/下颚/颈/耳整组） */
        public float biteOpen;
        /** 爪击挥出进度 0→1（驱动肩/大臂/小臂/爪整组协同） */
        public float clawProgress;
        /** 本次爪击是否由左臂挥出 */
        public boolean clawLeft;
    }

    public WerewolfRenderer(EntityRendererProvider.Context context) {
        super(context, new WerewolfModel(context.bakeLayer(WerewolfModel.LAYER_LOCATION)), 0.5F);
    }

    @Override
    public WerewolfRenderState createRenderState() {
        return new WerewolfRenderState();
    }

    @Override
    public void extractRenderState(WerewolfEntity entity, WerewolfRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.biteOpen = entity.getBiteOpen(partialTick);
        state.clawProgress = entity.getClawProgress(partialTick);
        state.clawLeft = entity.isClawLeft();
    }

    @Override
    public Identifier getTextureLocation(WerewolfRenderState state) {
        return TEXTURE;
    }
}
