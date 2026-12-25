package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 末影精灵渲染器：使用独立小模型 {@link EnderSpriteModel}，
 * 贴图 {@code textures/entity/ender_sprite.png}（64×64）。
 */
@OnlyIn(Dist.CLIENT)
public class EnderSpriteRenderer extends MobRenderer<EnderSpriteEntity, LivingEntityRenderState, EnderSpriteModel> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/entity/ender_sprite.png");

    public EnderSpriteRenderer(EntityRendererProvider.Context context) {
        super(context, new EnderSpriteModel(context.bakeLayer(EnderSpriteModel.LAYER_LOCATION)), 0.3F);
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
