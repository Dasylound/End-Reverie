package io.github.dasylound.end_reverie;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 冰雪女皇交易界面：上半部分 8 行兑换按钮（材料图标 + 文本 + 产物图标），下半部分玩家背包。
 * 背景贴图 {@code textures/gui/ice_queen_trade.png}（176×258），已画好按钮底板与槽位。
 */
public class IceQueenTradeScreen extends AbstractContainerScreen<IceQueenTradeMenu> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath("end_reverie", "textures/gui/ice_queen_trade.png");
    private static final int WIDTH = 176;
    private static final int HEIGHT = 258;

    private static final int ROW_X = 8;
    private static final int ROW_Y0 = 18;
    private static final int ROW_STEP = 18;
    private static final int ROW_W = 160;
    private static final int ROW_H = 17;

    public IceQueenTradeScreen(IceQueenTradeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
    }

    private static int rowAt(int relX, int relY) {
        if (relX < ROW_X || relX >= ROW_X + ROW_W) {
            return -1;
        }
        for (int i = 0; i < IceQueenTrades.OFFERS.length; i++) {
            int top = ROW_Y0 + i * ROW_STEP;
            if (relY >= top && relY < top + ROW_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        // 贴图就是 176×258 本尺寸：UV 归一化必须传真实贴图宽高（传 256 会只采样到左上角一部分）
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0.0F, 0.0F,
            this.imageWidth, this.imageHeight, this.imageWidth, this.imageHeight);

        int relX = mouseX - x;
        int relY = mouseY - y;
        int hovered = rowAt(relX, relY);

        for (int i = 0; i < IceQueenTrades.OFFERS.length; i++) {
            IceQueenTrades.Offer offer = IceQueenTrades.OFFERS[i];
            int top = ROW_Y0 + i * ROW_STEP;
            if (i == hovered) {
                graphics.fill(x + ROW_X + 1, y + top + 1,
                    x + ROW_X + ROW_W - 1, y + top + ROW_H - 1, 0x38FFFFFF);
            }
            // 左右图标：左材料、右产物（底框在贴图里是 x+2..x+19 / x+147..x+164、y0+1..y0+16）
            graphics.renderItem(new ItemStack(offer.cost), x + ROW_X + 3, y + top + 1);
            graphics.renderItem(new ItemStack(offer.result), x + ROW_X + ROW_W - 20, y + top + 1);
            // 中央文字：数量 + 物品名 → 数量 + 物品名；英文名过长时自动等比缩小，避免压到两侧图标
            Component label = Component.translatable("message.end_reverie.ice_queen.offer",
                offer.costCount, new ItemStack(offer.cost).getHoverName(),
                offer.resultCount, new ItemStack(offer.result).getHoverName());
            int color = i == hovered ? 0xFFFFFF : 0xE8F6FF;
            int textX = x + ROW_X + ROW_W / 2;
            int textY = y + top + 4;
            int textW = this.font.width(label);
            int maxTextW = ROW_W - 46;
            if (textW > maxTextW) {
                float scale = (float) maxTextW / textW;
                graphics.pose().pushMatrix();
                graphics.pose().translate(textX, textY);
                graphics.pose().scale(scale, scale);
                graphics.drawCenteredString(this.font, label, 0, 0, color);
                graphics.pose().popMatrix();
            } else {
                graphics.drawCenteredString(this.font, label, textX, textY, color);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawCenteredString(this.font, this.title,
            this.imageWidth / 2, 6, 0xEAF6FF);
        graphics.drawString(this.font, this.playerInventoryTitle, 8, IceQueenTradeMenu.INV_Y - 11, 0xCFE8FF, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            int relX = (int) event.x() - this.leftPos;
            int relY = (int) event.y() - this.topPos;
            int offer = rowAt(relX, relY);
            if (offer >= 0) {
                IceQueenTradeNetwork.sendToServer(this.menu.containerId, offer);
                if (this.minecraft != null) {
                    this.minecraft.getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
