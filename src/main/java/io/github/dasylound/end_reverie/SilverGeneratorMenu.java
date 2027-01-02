package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.SilverBatteryItem;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 银发电机菜单：
 * - 上方一排 9 个电池槽位，只收银质电池（石像鬼之核制银质电池）；
 * - 下方为标准玩家背包与快捷栏；
 * - 3 个数据槽向客户端同步当前供能源剩余能量 / 容量上限 / 供能源模式，
 *   供界面绘制能量条（高炉、转换器、电池三种来源都能看到能量）。
 */
public class SilverGeneratorMenu extends AbstractContainerMenu {
    private final Container container;
    private final DataSlot energySlot;
    private final DataSlot maxEnergySlot;
    private final DataSlot modeSlot;

    public SilverGeneratorMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(SilverGeneratorBlockEntity.BATTERY_SLOTS),
            new ContainerData() {
                private final int[] values = new int[3];
                @Override public int get(int index) { return values[index]; }
                @Override public void set(int index, int value) { values[index] = value; }
                @Override public int getCount() { return 3; }
            });
    }

    public SilverGeneratorMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(EndReverie.SILVER_GENERATOR_MENU.get(), containerId);
        this.container = container;

        // 电池槽位一排 9 格（物品格位于 8+i*18, 18）
        for (int i = 0; i < SilverGeneratorBlockEntity.BATTERY_SLOTS; i++) {
            final int index = i;
            this.addSlot(new Slot(container, index, 8 + index * 18, 18) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return SilverBatteryItem.isBattery(stack);
                }
            });
        }

        // 玩家背包 3×9 与快捷栏 9
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }

        this.energySlot = new DataSlot() {
            @Override public int get() { return data.get(0); }
            @Override public void set(int value) { data.set(0, value); }
        };
        this.maxEnergySlot = new DataSlot() {
            @Override public int get() { return data.get(1); }
            @Override public void set(int value) { data.set(1, value); }
        };
        this.modeSlot = new DataSlot() {
            @Override public int get() { return data.get(2); }
            @Override public void set(int value) { data.set(2, value); }
        };
        this.addDataSlot(this.energySlot);
        this.addDataSlot(this.maxEnergySlot);
        this.addDataSlot(this.modeSlot);
    }

    /** 机内电池剩余总能量。 */
    public int getTotalEnergy() {
        return this.energySlot.get();
    }

    /** 机内电池总容量（各电池容量之和）。 */
    public int getMaxEnergy() {
        int max = this.maxEnergySlot.get();
        return max > 0 ? max
            : SilverGeneratorBlockEntity.BATTERY_SLOTS
                * io.github.dasylound.end_reverie.item.SilverBatteryItem.CAPACITY_60S;
    }

    /** 当前供能源模式（0=未供能，1=高炉，2=转换器，3=电池）。 */
    public int getMode() {
        return this.modeSlot.get();
    }

    public float getEnergyProgress() {
        int max = getMaxEnergy();
        int energy = getTotalEnergy();
        return max > 0 ? Math.max(0.0F, Math.min(1.0F, (float) energy / max)) : 0.0F;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem();
        ItemStack copy = original.copy();
        if (index < SilverGeneratorBlockEntity.BATTERY_SLOTS) {
            if (!this.moveItemStackTo(copy, SilverGeneratorBlockEntity.BATTERY_SLOTS, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(copy, 0, SilverGeneratorBlockEntity.BATTERY_SLOTS, false)) {
            // 非银质电池不能进入电池槽位，保持原样
            return ItemStack.EMPTY;
        }
        if (copy.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }
}
