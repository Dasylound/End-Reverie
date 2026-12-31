package io.github.dasylound.end_reverie;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * 龙息银质信号源转换器 GUI（176×166）：
 * - 左侧能源槽由贴图画好槽位底框（槽位坐标见 {@link DragonBreathSilverConverterMenu}）；
 * - 中右侧是一条横向银质能量条，按能量 / 上限比例自左向右填充紫色；
 * - 能量条上方标注状态：被龙息云覆盖时切换为「龙息充能中」；
 * - 能量条下方显示数值「当前银质能量 / 上限」。
 */
public class DragonBreathSilverConverterScreen extends AbstractContainerScreen<DragonBreathSilverConverterMenu> {
    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath("end_reverie", "textures/gui/dragon_breath_silver_converter.png");
    private static final int WIDTH = 176;
    private static final int HEIGHT = 166;

    // 能量条内框（GUI 相对坐标）：与贴图绘制的凹槽对齐
    private static final int BAR_X = 58;
    private static final int BAR_Y = 42;
    private static final int BAR_W = 96;
    private static final int BAR_H = 12;

    public DragonBreathSilverConverterScreen(DragonBreathSilverConverterMenu menu, Inventory inventory, Component title) {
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

        float progress = this.menu.getEnergyProgress();
        int fillW = Math.round(BAR_W * progress);
        if (fillW > 0) {
            int bx = x + BAR_X;
            int by = y + BAR_Y;
            // 外层深紫、中层亮紫、顶部一条高光，呈现结晶能量条的质感
            graphics.fill(bx, by, bx + fillW, by + BAR_H, 0xFF6A2FB8);
            graphics.fill(bx, by + 1, bx + fillW, by + BAR_H - 1, 0xFF9B5CFF);
            graphics.fill(bx, by + 1, bx + fillW, by + 3, 0xFFD9B8FF);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 6, 0xFF404040, false);

        boolean charging = this.menu.isBreathing();
        Component label = Component.translatable(charging
            ? "gui.end_reverie.silver_energy.charging"
            : "gui.end_reverie.silver_energy");
        graphics.drawString(this.font, label, BAR_X, 30, charging ? 0xFF6A2FB8 : 0xFF404040, false);

        String value = this.menu.getSilverEnergy() + " / " + this.menu.getMaxSilverEnergy();
        int valueX = BAR_X + (BAR_W - this.font.width(value)) / 2;
        graphics.drawString(this.font, value, valueX, BAR_Y + BAR_H + 4, 0xFF404040, false);
    }
}
