package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 冰雪女王渲染器：自定义模型 {@link IceQueenModel} + 贴图 {@code textures/entity/ice_queen.png}。 */
@OnlyIn(Dist.CLIENT)
public class IceQueenRenderer extends MobRenderer<IceQueenEntity, LivingEntityRenderState, IceQueenModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/ice_queen.png");

    public IceQueenRenderer(EntityRendererProvider.Context context) {
        super(context, new IceQueenModel(context.bakeLayer(IceQueenModel.LAYER_LOCATION)), 0.6F);
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return TEXTURE;
    }
}
