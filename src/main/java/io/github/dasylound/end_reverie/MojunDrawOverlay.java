package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;

/**
 * 开场「抚剑入墨」的屏幕空间展示层：把整把剑水平、完整、脱离手地横在视野正中，
 * 剑尖在左、剑柄在右；右手位置随抚摸由左到右移动，剑身随之由白转黑。
 * 走 GUI 覆盖层，完全不受 item/handheld 的第一人称 display 变换干扰。
 */
public final class MojunDrawOverlay {
    private MojunDrawOverlay() {}

    public static void onAddLayers(AddGuiOverlayLayersEvent event) {
        event.getLayeredDraw().add(
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_draw"),
            MojunDrawOverlay::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !(player.getMainHandItem().getItem() instanceof MojunItem)) return;
        if (!MojunClientAnimation.isActive()) return;

        float wipe = MojunClientAnimation.wipe();
        int frame = Math.max(0, Math.min(16, Math.round(wipe * 16.0F)));
        Identifier tex = Identifier.fromNamespaceAndPath(
            EndReverie.MODID, "gui/mojun_draw_" + String.format("%02d", frame));

        int size = (int) (Math.min(g.guiWidth(), g.guiHeight()) * 0.62);
        int x = (g.guiWidth() - size) / 2;
        int y = (g.guiHeight() - size) / 2 - size / 8;
        g.blit(tex, x, y, size, size, 0.0F, 0.0F, 1.0F, 1.0F);

        // 手（抚过位置）：自左侧剑尖移向右侧剑柄，金色细痕
        float stroke = MojunClientAnimation.stroke();
        if (stroke > 0.0F && stroke < 1.0F) {
            int hx = x + (int) (size * (0.08F + 0.84F * stroke));
            int hy = y + size / 2;
            g.fill(hx - 1, hy - size / 9, hx + 1, hy + size / 9, 0xE6D2A87A);
        }
    }
}
