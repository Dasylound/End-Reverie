package io.github.dasylound.end_reverie.terminal;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 新末终端 GUI：5×5 合成网格。孔位贴图与 Menu 槽位坐标严格对齐。 */
public class ReverieTerminalScreen extends AbstractContainerScreen<ReverieTerminalMenu> {
    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath("end_reverie", "textures/gui/reverie_terminal.png");
    private static final int WIDTH = 229;
    private static final int HEIGHT = 215;
    // 动力槽 GUI 局部坐标（与 Menu 中 addSlot 的位置一致）
    private static final int POWER_X = 136;
    private static final int POWER_Y = 110;
    private static final int SLOT_SIZE = 16;

    public ReverieTerminalScreen(ReverieTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        // 背包主区从 y=133 起，标签放在其上方
        this.inventoryLabelY = 122;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = getGuiLeft();
        int y = getGuiTop();
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0.0F, 0.0F, WIDTH, HEIGHT, 256, 256);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 标题「新末终端」写在 5×5 第一格正上方；背包标签「物品栏」贴在背包上方
        graphics.drawString(this.font, this.title, 43, 6, 0xFF333333, false);
        graphics.drawString(this.font, this.playerInventoryTitle, 36, this.inventoryLabelY, 0xFF374247, false);
        // 动力提示：与动力槽同一行、槽位左侧，未通电时红色醒目
        if (this.menu.isPowered()) {
            graphics.drawString(this.font, Component.translatable("gui.end_reverie.reverie_terminal.powered"),
                43, 112, 0xFF2E7D32, false);
        } else {
            graphics.drawString(this.font, Component.translatable("gui.end_reverie.reverie_terminal.unpowered"),
                43, 112, 0xFFC62828, true);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        // 悬停动力槽时显示供能说明
        int lx = mouseX - getGuiLeft();
        int ly = mouseY - getGuiTop();
        if (lx >= POWER_X && lx < POWER_X + SLOT_SIZE && ly >= POWER_Y && ly < POWER_Y + SLOT_SIZE) {
            graphics.renderComponentTooltip(this.font,
                List.of(Component.translatable("tooltip.end_reverie.reverie_terminal_power")),
                mouseX, mouseY, ItemStack.EMPTY);
        }
    }
}
