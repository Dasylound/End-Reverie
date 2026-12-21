package io.github.dasylound.end_reverie.terminal;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** 新末终端 GUI：5×5 合成网格。孔位贴图与 Menu 槽位坐标严格对齐。 */
public class ReverieTerminalScreen extends AbstractContainerScreen<ReverieTerminalMenu> {
    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath("end_reverie", "textures/gui/reverie_terminal.png");
    private static final int WIDTH = 176;
    private static final int HEIGHT = 228;

    public ReverieTerminalScreen(ReverieTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        // 背包主区从 y=133 起，标签放在其上方（按你修正后的贴图再下移 4px）
        this.inventoryLabelY = 128;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = getGuiLeft();
        int y = getGuiTop();
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0.0F, 0.0F, WIDTH, HEIGHT, 256, 256);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 标题「新末终端」再下移 2px；背包标签保持不动
        graphics.drawString(this.font, this.title, this.imageWidth / 2 - this.font.width(this.title) / 2 + 1, 9, 0xFFFFFFFF, false);
        graphics.drawString(this.font, this.playerInventoryTitle, 7, this.inventoryLabelY, 0xFF374247, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
