package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.SilverGlintRenderTypes;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 把 SPECIAL 光效（银特质物品走此分支）的紫色贴图替换为蓝白色。
 *
 * 原版 getSpecialFoilBuffer 在 SPECIAL 分支里调用
 * RenderTypes.glint() / glintTranslucent() 取紫色光效 RenderType。
 * 这里把这两个调用换成银粉的蓝白 RenderType。
 *
 * 普通附魔（锋利等）走的是 STANDARD 分支的 getFoilBuffer，不受本 mixin 影响，
 * 因此仍保持原版紫光。
 */
@Mixin(ItemRenderer.class)
public abstract class SilverGlintBufferMixin {

    @Redirect(
        method = "getSpecialFoilBuffer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;glintTranslucent()Lnet/minecraft/client/renderer/rendertype/RenderType;")
    )
    private static RenderType endReverie$silverGlintTranslucent() {
        return SilverGlintRenderTypes.glintTranslucent();
    }

    @Redirect(
        method = "getSpecialFoilBuffer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;glint()Lnet/minecraft/client/renderer/rendertype/RenderType;")
    )
    private static RenderType endReverie$silverGlint() {
        return SilverGlintRenderTypes.glint();
    }
}
