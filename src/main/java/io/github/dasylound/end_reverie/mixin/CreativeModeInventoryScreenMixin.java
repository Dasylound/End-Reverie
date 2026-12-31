package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.Accessories;
import io.github.dasylound.end_reverie.AccessoryNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * 创造模式物品栏界面（{@link CreativeModeInventoryScreen}）对饰品槽的适配。
 *
 * <p>生存模式的背包界面（InventoryScreen）会直接按 InventoryMenu 的槽位坐标绘制槽位，
 * 而创造模式的「生存物品栏」标签页（{@code selectedTab.type == INVENTORY}）是
 * 在 {@code selectTab} 里把 {@code player.inventoryMenu.slots} 逐个包成 SlotWrapper 并
 * 按固定公式重新分配坐标的：原版只认识前 46 个槽位，我们追加的第 47 个槽位（index 46）
 * 会落进 {@code x = 9 + (index-9)%9*18, y = 112}，正好压在快捷栏第 3 格上。
 *
 * <p>这里做三件事：
 * <ul>
 *   <li>用 {@code @ModifyArgs} 在 SlotWrapper 构造时把饰品槽改摆到盔甲栏右侧的空白区
 *       （面板坐标 126,20），其余槽位保持原样，原版的悬停高亮、物品提示与点击逻辑全部照常工作；</li>
 *   <li>在 {@code renderBg} 末尾给该位置补画 18×18 的槽位底图（创造标签页背景贴图里没有这一格）；</li>
 *   <li>创造界面的点击走 {@code inventoryMenu.clicked(...)} 修改本地数据，但随后的
 *       {@code handleCreativeModeItemAdd(stack, 46)} 会被服务端以 slotNum 超范围（1..45）丢弃，
 *       所以在 {@code slotClicked} 返回后把饰品槽当前内容通过饰品通道同步给服务端。</li>
 * </ul>
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {

    private static final Identifier END_REVERIE$SLOT_SPRITE =
        Identifier.fromNamespaceAndPath("minecraft", "container/slot");

    /** 饰品槽在创造「生存物品栏」标签页中的面板坐标：盔甲栏（x=107..125）右侧空白处，与副手槽同高（y=20）。 */
    private static final int END_REVERIE$SLOT_X = 128;
    private static final int END_REVERIE$SLOT_Y = 20;

    @ModifyArgs(method = "selectTab", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$SlotWrapper;<init>(Lnet/minecraft/world/inventory/Slot;III)V"))
    private void endReverie$positionAccessorySlot(Args args) {
        Slot target = (Slot) args.get(0);
        if (target != null && target.index == Accessories.SLOT_INDEX) {
            args.set(2, END_REVERIE$SLOT_X);
            args.set(3, END_REVERIE$SLOT_Y);
        }
    }

    @Inject(method = "renderBg", at = @At("TAIL"))
    private void endReverie$drawAccessorySlot(GuiGraphics graphics, float partialTick, int mouseX, int mouseY,
                                              CallbackInfo ci) {
        CreativeModeInventoryScreen screen = (CreativeModeInventoryScreen) (Object) this;
        if (!screen.isInventoryOpen()) return;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, END_REVERIE$SLOT_SPRITE,
            screen.getGuiLeft() + END_REVERIE$SLOT_X - 1,
            screen.getGuiTop() + END_REVERIE$SLOT_Y - 1, 18, 18);
    }

    @Inject(method = "slotClicked", at = @At("RETURN"))
    private void endReverie$syncAccessorySlot(Slot slot, int slotId, int mouseButton, ClickType clickType,
                                              CallbackInfo ci) {
        CreativeModeInventoryScreen screen = (CreativeModeInventoryScreen) (Object) this;
        if (!screen.isInventoryOpen()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        // 创造模式没有标准的容器点击包，slotNum 46 的创造槽位包会被服务端忽略，这里改为走饰品通道
        AccessoryNetwork.sendSet(Accessories.getAccessory(player));
    }
}
