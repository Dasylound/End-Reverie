package io.github.dasylound.end_reverie.terminal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 新末终端的方块实体：持有 25 格合成输入，除非被打断否则内容会保留。
 */
public class ReverieTerminalBlockEntity extends BlockEntity implements MenuProvider, Container {
    public static final int GRID = 5;
    public static final int SIZE = GRID * GRID;
    private final ItemStack[] items = new ItemStack[SIZE];
    /** 动力槽：放入红石块后终端才能合成。 */
    private ItemStack powerItem = ItemStack.EMPTY;

    public ReverieTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverieTerminalRegisters.REVERIE_TERMINAL_BLOCK_ENTITY.get(), pos, state);
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
    }

    public ItemStack getPowerItem() { return powerItem; }
    public void setPowerItem(ItemStack stack) {
        this.powerItem = stack;
        setChanged();
    }
    public boolean isPowered() { return powerItem.is(net.minecraft.world.item.Items.REDSTONE_BLOCK); }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.end_reverie.reverie_terminal");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ReverieTerminalMenu(containerId, inventory, worldPosition);
    }

    // ---------- Container ----------
    @Override public int getContainerSize() { return SIZE; }
    @Override public boolean isEmpty() {
        for (ItemStack s : items) if (!s.isEmpty()) return false;
        return true;
    }
    @Override public ItemStack getItem(int slot) { return items[slot]; }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack s = items[slot];
        if (s.isEmpty()) return ItemStack.EMPTY;
        int n = Math.min(count, s.getCount());
        ItemStack out = s.split(n);
        if (s.isEmpty()) items[slot] = ItemStack.EMPTY;
        setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) {
        ItemStack s = items[slot];
        items[slot] = ItemStack.EMPTY;
        return s;
    }
    @Override public void setItem(int slot, ItemStack stack) {
        items[slot] = stack;
        setChanged();
    }
    @Override public void setChanged() { super.setChanged(); }
    @Override public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }
    @Override public void clearContent() {
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
        setChanged();
    }

    // ---------- NBT（1.21.11 用 ValueInput / ValueOutput）----------
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
        powerItem = input.read("PowerItem", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        for (net.minecraft.world.level.storage.ValueInput child
                : input.childrenListOrEmpty("Items")) {
            int slot = child.getIntOr("Slot", -1);
            if (slot >= 0 && slot < SIZE) {
                items[slot] = child.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            }
        }
    }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);
        if (!powerItem.isEmpty()) {
            output.store("PowerItem", ItemStack.CODEC, powerItem);
        }
        var list = output.childrenList("Items");
        for (int i = 0; i < SIZE; i++) {
            if (!items[i].isEmpty()) {
                var child = list.addChild();
                child.putInt("Slot", i);
                child.store("item", ItemStack.CODEC, items[i]);
            }
        }
    }
}
