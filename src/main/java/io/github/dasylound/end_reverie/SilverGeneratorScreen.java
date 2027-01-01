package io.github.dasylound.end_reverie;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * 银发电机 GUI（176×166）：
 * - 上方一排 9 个电池槽位由贴图画好槽位底框（槽位坐标见 {@link SilverGeneratorMenu}）；
 * - 槽位下方是一条横向银质能量条，显示「当前供能源」的能量：
 *   高炉燃料（橙色）、龙息转换器（紫色，含机内缓冲）、机内电池（青蓝色）；
 * - 能量条下方显示数值「当前银质能量 / 容量上限」。
 */
public class SilverGeneratorScreen extends AbstractContainerScreen<SilverGeneratorMenu> {
    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath("end_reverie", "textures/gui/silver_generator.png");
    private static final int WIDTH = 176;
    private static final int HEIGHT = 166;

    // 能量条内框（GUI 相对坐标）：与贴图绘制的凹槽对齐
    private static final int BAR_X = 58;
    private static final int BAR_Y = 52;
    private static final int BAR_W = 96;
    private static final int BAR_H = 12;

    // 三种供能源的能量条配色：外层深色 / 中层主色 / 顶部高光
    private static final int[] BAR_DARK  = {0xFF3A3A3A, 0xFF9E5A18, 0xFF6A2FB8, 0xFF1F6E86};
    private static final int[] BAR_MAIN  = {0xFF6E6E6E, 0xFFE08A2A, 0xFF9B5CFF, 0xFF3FA8C8};
    private static final int[] BAR_GLOSS = {0xFFC9C9C9, 0xFFFFD9A8, 0xFFD9B8FF, 0xFFBCE8F8};

    public SilverGeneratorScreen(SilverGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0.0F, 0.0F,
            WIDTH, HEIGHT, WIDTH, HEIGHT);

        int mode = this.menu.getMode();
        float progress = this.menu.getEnergyProgress();
        int fillW = Math.round(BAR_W * progress);
        if (fillW > 0 && mode > 0) {
            int bx = x + BAR_X;
            int by = y + BAR_Y;
            // 外层深色、中层主色、顶部一条高光，按供能源着色
            graphics.fill(bx, by, bx + fillW, by + BAR_H, BAR_DARK[mode]);
            graphics.fill(bx, by + 1, bx + fillW, by + BAR_H - 1, BAR_MAIN[mode]);
            graphics.fill(bx, by + 1, bx + fillW, by + 3, BAR_GLOSS[mode]);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 6, 0xFF404040, false);

        int mode = this.menu.getMode();
        String key = switch (mode) {
            case SilverGeneratorBlockEntity.MODE_FURNACE -> "gui.end_reverie.silver_generator.energy_furnace";
            case SilverGeneratorBlockEntity.MODE_CONVERTER -> "gui.end_reverie.silver_generator.energy_converter";
            case SilverGeneratorBlockEntity.MODE_BATTERY -> "gui.end_reverie.silver_generator.battery_energy";
            default -> "gui.end_reverie.silver_generator.idle";
        };
        Component label = Component.translatable(key);
        graphics.drawString(this.font, label, BAR_X, 40, 0xFF404040, false);

        if (mode > 0 && this.menu.getMaxEnergy() > 0) {
            String value = this.menu.getTotalEnergy() + " / " + this.menu.getMaxEnergy();
            int valueX = BAR_X + (BAR_W - this.font.width(value)) / 2;
            graphics.drawString(this.font, value, valueX, BAR_Y + BAR_H + 4, 0xFF404040, false);
        }
    }
}
