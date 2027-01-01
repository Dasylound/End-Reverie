package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.Accessories;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 背包界面：在背景绘制完成后补画饰品槽的格子底图。
 * 饰品槽位于副手槽正上方（面板坐标 77,44），原版背包贴图该处是空白面板，需要自己画 18×18 槽位框；
 * 槽内物品与空槽提示图标由原版 {@code AbstractContainerScreen.renderSlot} 按菜单槽位自动绘制。
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {

    private static final Identifier END_REVERIE$SLOT_SPRITE =
        Identifier.fromNamespaceAndPath("minecraft", "container/slot");

    @Inject(method = "renderBg", at = @At("TAIL"))
    private void endReverie$drawAccessorySlot(GuiGraphics graphics, float partialTick, int mouseX, int mouseY,
                                              CallbackInfo ci) {
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, END_REVERIE$SLOT_SPRITE,
            screen.getGuiLeft() + Accessories.SLOT_X - 1,
            screen.getGuiTop() + Accessories.SLOT_Y - 1, 18, 18);
    }
}
