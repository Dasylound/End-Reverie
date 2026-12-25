package io.github.dasylound.end_reverie;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** 淬炼台 GUI：按 quench_table.png 对齐，圆形下方的 16×16 区域绘制影化粉热量条。 */
public class QuenchTableScreen extends AbstractContainerScreen<QuenchTableMenu> {
    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath("end_reverie", "textures/gui/quench_table.png");
    private static final int WIDTH = 216;
    private static final int HEIGHT = 176;

    public QuenchTableScreen(QuenchTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = getGuiLeft();
        int y = getGuiTop();
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0.0F, 0.0F, WIDTH, HEIGHT, 256, 256);
        // 热量条：圆形下方槽位内，按剩余燃烧时间自下而上填充
        float progress = this.menu.getBurnProgress();
        int bx = x + 177;
        int by = y + 113;
        int bh = 14;
        graphics.fill(bx, by, bx + 14, by + bh, 0xFF2B2320);
        int fill = (int) (bh * progress);
        if (fill > 0) {
            graphics.fill(bx, by + bh - fill, bx + 14, by + bh, 0xFFE86A2A);
            graphics.fill(bx + 2, by + bh - fill, bx + 12, by + bh, 0xFFFFB44C);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 贴图无标题区，保留空白
    }
}
