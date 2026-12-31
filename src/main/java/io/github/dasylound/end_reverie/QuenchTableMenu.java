package io.github.dasylound.end_reverie;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 淬炼台菜单：按 cuilian.png 对齐全部槽位。 */
public class QuenchTableMenu extends AbstractContainerMenu {
    private final Container container;
    private final DataSlot burnTimeSlot;
    private final DataSlot burnTotalSlot;

    public QuenchTableMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(QuenchTableBlockEntity.SIZE),
            new ContainerData() {
                private final int[] values = new int[2];
                @Override public int get(int index) { return values[index]; }
                @Override public void set(int index, int value) { values[index] = value; }
                @Override public int getCount() { return 2; }
            });
    }

    public QuenchTableMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(EndReverie.QUENCH_TABLE_MENU.get(), containerId);
        this.container = container;
        // 左侧 2×2 输入格：按 quench_table.png 格子底色量出的坐标
        int[] xs = {9, 27, 10, 28};
        int[] ys = {49, 48, 67, 66};
        for (int i = 0; i < 4; i++) {
            this.addSlot(new Slot(container, i, xs[i], ys[i]));
        }
        // 圆形火焰图案里的燃料格：仅影化粉
        this.addSlot(new Slot(container, QuenchTableBlockEntity.FUEL_SLOT, 178, 82) {
            @Override public boolean mayPlace(ItemStack stack) {
                return stack.is(EndReverie.SHADOW_POWDER.get());
            }
        });
        // 热量条下方两格：占位箱
        this.addSlot(new Slot(container, 5, 183, 126));
        this.addSlot(new Slot(container, 6, 183, 152));

        // 玩家背包 3×9 与快捷栏 9（按贴图 y=102/120/138 与 y=160）
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 102 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 160));
        }

        this.burnTimeSlot = new DataSlot() {
            @Override public int get() { return data.get(0); }
            @Override public void set(int value) { data.set(0, value); }
        };
        this.burnTotalSlot = new DataSlot() {
            @Override public int get() { return data.get(1); }
            @Override public void set(int value) { data.set(1, value); }
        };
        this.addDataSlot(this.burnTimeSlot);
        this.addDataSlot(this.burnTotalSlot);
    }

    public float getBurnProgress() {
        int total = this.burnTotalSlot.get();
        int time = this.burnTimeSlot.get();
        return total > 0 && time > 0 ? (float) time / total : 0.0F;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem();
        ItemStack copy = original.copy();
        if (index < QuenchTableBlockEntity.SIZE) {
            if (!this.moveItemStackTo(copy, QuenchTableBlockEntity.SIZE, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(copy, 0, QuenchTableBlockEntity.SIZE, false)) {
            return ItemStack.EMPTY;
        }
        if (copy.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }
}
