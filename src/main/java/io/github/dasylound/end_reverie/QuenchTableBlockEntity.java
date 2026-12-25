package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 淬炼台方块实体：4 个输入格 + 影化粉燃料格 + 2 个占位箱格。
 * 输入 4 格对应「锻造台三格 + 1 个任意格」，具体配方待定，因此当前只提供容器与燃料热量条。
 */
public class QuenchTableBlockEntity extends BlockEntity implements MenuProvider, Container {
    public static final int SIZE = 7;
    public static final int FUEL_SLOT = 4;
    public static final int BURN_TOTAL = 200;
    private final ItemStack[] items = new ItemStack[SIZE];
    private int burnTime;
    private int burnTotal;

    public final ContainerData dataAccess = new ContainerData() {
        @Override public int get(int index) { return index == 0 ? burnTime : index == 1 ? burnTotal : 0; }
        @Override public void set(int index, int value) {
            if (index == 0) burnTime = value;
            else if (index == 1) burnTotal = value;
        }
        @Override public int getCount() { return 2; }
    };

    public QuenchTableBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.QUENCH_TABLE_BE.get(), pos, state);
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
    }

    public float getBurnProgress() {
        return burnTotal > 0 && burnTime > 0 ? (float) burnTime / burnTotal : 0.0F;
    }

    public static void tick(net.minecraft.server.level.ServerLevel level, BlockPos pos,
                            BlockState state, QuenchTableBlockEntity be) {
        if (be.burnTime > 0) {
            be.burnTime--;
            be.setChanged();
        }
        if (be.burnTime <= 0 && be.items[FUEL_SLOT].is(EndReverie.SHADOW_POWDER.get())) {
            be.items[FUEL_SLOT].shrink(1);
            if (be.items[FUEL_SLOT].isEmpty()) be.items[FUEL_SLOT] = ItemStack.EMPTY;
            be.burnTime = BURN_TOTAL;
            be.burnTotal = BURN_TOTAL;
            be.setChanged();
        }
    }

    @Override public Component getDisplayName() {
        return Component.translatable("container.end_reverie.quench_table");
    }

    @Override public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new QuenchTableMenu(containerId, inventory, this, dataAccess);
    }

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
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() {
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
        setChanged();
    }
    @Override public void setChanged() { super.setChanged(); }

    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
        burnTime = input.getIntOr("BurnTime", 0);
        burnTotal = input.getIntOr("BurnTotal", 0);
        for (net.minecraft.world.level.storage.ValueInput child : input.childrenListOrEmpty("Items")) {
            int slot = child.getIntOr("Slot", -1);
            if (slot >= 0 && slot < SIZE) {
                items[slot] = child.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            }
        }
    }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("BurnTime", burnTime);
        output.putInt("BurnTotal", burnTotal);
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
