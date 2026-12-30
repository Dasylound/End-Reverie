package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 冰雪女皇交易菜单：不设容器槽位，只带玩家背包 3×9 + 快捷栏 9 格，
 * 上半部分 8 行兑换按钮由 {@link IceQueenTradeScreen} 绘制并通过 {@link IceQueenTradeNetwork} 触发。
 */
public class IceQueenTradeMenu extends AbstractContainerMenu {

    /** 背包 3×9 起始 y（与贴图 176×258 的槽位对齐） */
    public static final int INV_Y = 178;
    /** 快捷栏 9 格起始 y */
    public static final int HOTBAR_Y = INV_Y + 58;

    private final Inventory inventory;

    public IceQueenTradeMenu(int containerId, Inventory inventory) {
        super(EndReverie.ICE_QUEEN_TRADE_MENU.get(), containerId);
        this.inventory = inventory;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack original = slot.getItem().copy();
        ItemStack stack = slot.getItem().copy();
        boolean moved;
        if (index < 27) {
            moved = this.moveItemStackTo(stack, 27, 36, false);
        } else {
            moved = this.moveItemStackTo(stack, 0, 27, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive();
    }

    /** 服务端收到兑换请求后调用：执行兑换并同步界面槽位 */
    public void handleOffer(Player player, int index) {
        if (IceQueenTrades.execute(player, index)) {
            this.broadcastChanges();
        }
    }
}
