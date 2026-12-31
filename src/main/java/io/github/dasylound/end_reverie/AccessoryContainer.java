package io.github.dasylound.end_reverie;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 饰品槽的容器视图：不另存物品，直接读写玩家装备表的 {@link net.minecraft.world.entity.EquipmentSlot#BODY} 位，
 * 因此饰品槽里的物品与玩家存档、佩戴判定、同步逻辑天然是同一份数据。
 */
public final class AccessoryContainer implements Container {

    private final Player player;

    public AccessoryContainer(Player player) {
        this.player = player;
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return Accessories.getAccessory(this.player).isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot == 0 ? Accessories.getAccessory(this.player) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot != 0) return ItemStack.EMPTY;
        ItemStack current = Accessories.getAccessory(this.player);
        if (current.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        ItemStack removed = current.split(Math.min(amount, current.getCount()));
        if (current.isEmpty()) {
            Accessories.setAccessory(this.player, ItemStack.EMPTY);
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (slot != 0) return ItemStack.EMPTY;
        ItemStack current = Accessories.getAccessory(this.player);
        Accessories.setAccessory(this.player, ItemStack.EMPTY);
        return current;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot != 0) return;
        ItemStack value = stack == null ? ItemStack.EMPTY
            : (stack.getCount() > 1 ? stack.copyWithCount(1) : stack);
        Accessories.setAccessory(this.player, value);
    }

    @Override
    public void setChanged() {
        // 实际数据在玩家装备表里，服务端的 tick 比对会负责广播同步。
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public void clearContent() {
        Accessories.setAccessory(this.player, ItemStack.EMPTY);
    }
}
