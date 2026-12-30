package io.github.dasylound.end_reverie;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * 末狱亘古之炉菜单：界面、槽位坐标与配方书完全沿用原版熔炉，
 * 唯一区别是燃料判定只认龙息瓶（煤炭、岩浆桶、木板等一律不放不烧）。
 */
public class AncientNetherFurnaceMenu extends AbstractFurnaceMenu {

    public AncientNetherFurnaceMenu(int containerId, Inventory inventory) {
        super(EndReverie.ANCIENT_NETHER_FURNACE_MENU.get(),
            RecipeType.SMELTING,
            RecipePropertySet.FURNACE_INPUT,
            RecipeBookType.FURNACE,
            containerId, inventory);
        installDragonBreathFuelSlot();
    }

    public AncientNetherFurnaceMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(EndReverie.ANCIENT_NETHER_FURNACE_MENU.get(),
            RecipeType.SMELTING,
            RecipePropertySet.FURNACE_INPUT,
            RecipeBookType.FURNACE,
            containerId, inventory, container, data);
        installDragonBreathFuelSlot();
    }

    /** 把原版燃料槽换成只收龙息瓶的槽（同时挡掉原版 FurnaceFuelSlot 放行的空桶）。 */
    private void installDragonBreathFuelSlot() {
        this.slots.set(1, new FurnaceFuelSlot(this, this.slots.get(1).container, 1, 56, 53) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(Items.DRAGON_BREATH);
            }
        });
    }

    /** 快捷转移（Shift+点击）只把龙息瓶送进燃料槽。 */
    @Override
    protected boolean isFuel(ItemStack stack) {
        return stack.is(Items.DRAGON_BREATH);
    }
}
