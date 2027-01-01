package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.ExecutorSwordItem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;

/**
 * 代行者之剑的客户端蓄力条（参考马匹跳跃条）：
 * 在快捷栏上方绘制三段式横条，蓄力值在 0→满→0 之间往返摆动；每段对应 1 把飞剑，
 * 手中只有 1/2 把时超出可用数量的段位显示为暗色不可用，右侧标注当前松手将射出的数量。
 */
public final class ExecutorSwordClient {

    private static final Identifier LAYER_ID = Identifier.fromNamespaceAndPath(EndReverie.MODID, "executor_sword_charge_bar");

    private static final int SEG_W = 36;
    private static final int SEG_H = 8;
    private static final int GAP = 4;
    private static final int BAR_ABOVE_HOTBAR = 74;

    private ExecutorSwordClient() {
    }

    /** 在快捷栏图层组中、经验条之上插入蓄力条图层。 */
    public static void onAddGuiLayers(AddGuiOverlayLayersEvent event) {
        event.getLayeredDraw().addAbove(
            ForgeLayeredDraw.HOTBAR_AND_DECOS,
            LAYER_ID,
            ForgeLayeredDraw.EXPERIENCE_LEVEL,
            ExecutorSwordClient::renderChargeBar);
    }

    private static void renderChargeBar(GuiGraphics gg, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui) return;
        if (!player.isUsingItem()) return;
        ItemStack stack = player.getUseItem();
        if (!(stack.getItem() instanceof ExecutorSwordItem)) return;

        int available = Mth.clamp(stack.getCount(), 0, ExecutorSwordItem.MAX_STACK);
        if (available <= 0) return;

        int elapsed = Math.max(0, stack.getUseDuration(player) - player.getUseItemRemainingTicks());
        float charge = ExecutorSwordItem.chargeAt(elapsed);
        int selected = ExecutorSwordItem.selectedCount(charge, available);

        int totalW = SEG_W * ExecutorSwordItem.MAX_STACK + GAP * (ExecutorSwordItem.MAX_STACK - 1);
        int x0 = (gg.guiWidth() - totalW) / 2;
        int y0 = gg.guiHeight() - BAR_ABOVE_HOTBAR;

        // 背板
        gg.fill(x0 - 3, y0 - 3, x0 + totalW + 3, y0 + SEG_H + 3, 0x90000000);

        for (int s = 0; s < ExecutorSwordItem.MAX_STACK; s++) {
            int x = x0 + s * (SEG_W + GAP);
            boolean usable = s < available;
            // 段底：可用段为深蓝灰，不可用段为更暗的灰色
            gg.fill(x, y0, x + SEG_W, y0 + SEG_H, usable ? 0xC01B2836 : 0x70101418);
            if (usable) {
                float fill = Mth.clamp(charge * available - s, 0.0F, 1.0F);
                int w = Math.round(SEG_W * fill);
                if (w > 0) {
                    int color = (s == selected - 1) ? 0xFFEAF6FF : 0xFF8FC6E8;
                    gg.fill(x, y0, x + w, y0 + SEG_H, color);
                    // 高光细线，模拟马匹跳跃条
                    gg.fill(x, y0, x + w, y0 + 1, 0xFFFFFFFF);
                }
            }
            // 段外框
            gg.vLine(x, y0, y0 + SEG_H - 1, 0xB0000000);
            gg.vLine(x + SEG_W - 1, y0, y0 + SEG_H - 1, 0xB0000000);
        }
    }
}
