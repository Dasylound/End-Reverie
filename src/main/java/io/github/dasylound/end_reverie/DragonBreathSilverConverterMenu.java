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
import net.minecraft.world.item.Items;

/**
 * 龙息银质信号源转换器菜单：
 * - 左侧一个能源槽（槽位 0），只接受龙息瓶；
 * - 下方为标准玩家背包与快捷栏；
 * - 3 个数据槽向客户端同步银质能量 / 上限 / 是否正被龙息覆盖，供界面绘制能量条。
 */
public class DragonBreathSilverConverterMenu extends AbstractContainerMenu {
    private final Container container;
    private final DataSlot energySlot;
    private final DataSlot maxEnergySlot;
    private final DataSlot breathingSlot;

    public DragonBreathSilverConverterMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(DragonBreathSilverConverterBlockEntity.SIZE),
            new ContainerData() {
                private final int[] values = new int[3];
                @Override public int get(int index) { return values[index]; }
                @Override public void set(int index, int value) { values[index] = value; }
                @Override public int getCount() { return 3; }
            });
    }

    public DragonBreathSilverConverterMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(EndReverie.DRAGON_BREATH_SILVER_CONVERTER_MENU.get(), containerId);
        this.container = container;

        // 左侧能源槽位：只接受龙息瓶（按 GUI 贴图槽位坐标放置）
        this.addSlot(new Slot(container, DragonBreathSilverConverterBlockEntity.SILVER_SLOT, 26, 40) {
            @Override public boolean mayPlace(ItemStack stack) {
                return stack.is(Items.DRAGON_BREATH);
            }
        });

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
        this.breathingSlot = new DataSlot() {
            @Override public int get() { return data.get(2); }
            @Override public void set(int value) { data.set(2, value); }
        };
        this.addDataSlot(this.energySlot);
        this.addDataSlot(this.maxEnergySlot);
        this.addDataSlot(this.breathingSlot);
    }

    public int getSilverEnergy() {
        return this.energySlot.get();
    }

    public int getMaxSilverEnergy() {
        int max = this.maxEnergySlot.get();
        return max > 0 ? max : DragonBreathSilverConverterBlockEntity.MAX_SILVER_ENERGY;
    }

    public float getEnergyProgress() {
        int max = getMaxSilverEnergy();
        int energy = getSilverEnergy();
        return max > 0 ? Math.max(0.0F, Math.min(1.0F, (float) energy / max)) : 0.0F;
    }

    public boolean isBreathing() {
        return this.breathingSlot.get() != 0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem();
        ItemStack copy = original.copy();
        if (index < DragonBreathSilverConverterBlockEntity.SIZE) {
            if (!this.moveItemStackTo(copy, DragonBreathSilverConverterBlockEntity.SIZE, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(copy, 0, DragonBreathSilverConverterBlockEntity.SIZE, false)) {
            // 快捷栏里的非龙息瓶物品不能进入能源槽，保持原样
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
