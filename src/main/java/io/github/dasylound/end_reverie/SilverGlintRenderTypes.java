package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;

/**
 * 银特质专用光效 RenderType：把原版附魔的紫色光效替换为蓝白色。
 *
 * 构建方式照搬原版 {@code RenderTypes.GLINT} / {@code ENTITY_GLINT}：
 * 同一条 GLINT 渲染管线、同一种 GLINT 贴图变换，
 * 只把采样贴图从原版 enchanted_glint_item 换成银粉的蓝白光效贴图。
 */
public final class SilverGlintRenderTypes {

    private static final RenderType GLINT = createGlint(TextureTransform.GLINT_TEXTURING);
    private static final RenderType ENTITY_GLINT = createGlint(TextureTransform.ENTITY_GLINT_TEXTURING);

    private static RenderType createGlint(TextureTransform transform) {
        RenderSetup setup = RenderSetup.builder(RenderPipelines.GLINT)
            .withTexture("Sampler0", EndReverie.id("textures/misc/silver_glint.png"))
            .setTextureTransform(transform)
            .createRenderSetup();
        return RenderType.create("end_reverie_silver_glint", setup);
    }

    /** 物品/第一人称手持用的蓝白光效（对应原版 RenderTypes.glint / glintTranslucent） */
    public static RenderType glint() {
        return GLINT;
    }

    /** 半透明物品用的蓝白光效（对应原版 RenderTypes.glintTranslucent） */
    public static RenderType glintTranslucent() {
        return GLINT;
    }

    /** 实体身上(穿戴盔甲)用的蓝白光效（对应原版 RenderTypes.entityGlint） */
    public static RenderType entityGlint() {
        return ENTITY_GLINT;
    }

    private SilverGlintRenderTypes() {}
}
