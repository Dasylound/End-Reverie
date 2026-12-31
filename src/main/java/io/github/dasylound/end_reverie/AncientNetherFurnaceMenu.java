package io.github.dasylound.end_reverie;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * 末狱亘古之炉菜单：与原版熔炉完全同构（槽位、火焰、配方书），
 * 只把原版 isFuel 判定改为「龙息瓶是唯一燃料」。
 *
 * 保留原版 FurnaceFuelSlot 本身，不再替换槽对象：
 * 原版 FurnaceFuelSlot.mayPlace 直接调用 menu.isFuel(stack)，
 * 因此龙息瓶一定可以放进燃料槽，煤炭之类一律被 isFuel 挡下；
 * 空桶则由方块实体的 canPlaceItem/setItem 兜底拒绝。
 */
public class AncientNetherFurnaceMenu extends AbstractFurnaceMenu {

    public AncientNetherFurnaceMenu(int containerId, Inventory inventory) {
        super(EndReverie.ANCIENT_NETHER_FURNACE_MENU.get(),
            RecipeType.SMELTING,
            RecipePropertySet.FURNACE_INPUT,
            RecipeBookType.FURNACE,
            containerId, inventory);
    }

    public AncientNetherFurnaceMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(EndReverie.ANCIENT_NETHER_FURNACE_MENU.get(),
            RecipeType.SMELTING,
            RecipePropertySet.FURNACE_INPUT,
            RecipeBookType.FURNACE,
            containerId, inventory, container, data);
    }

    /** 原版燃料槽 mayPlace 与 Shift+快捷转移都走这里：只认龙息瓶。 */
    @Override
    protected boolean isFuel(ItemStack stack) {
        return stack.is(Items.DRAGON_BREATH);
    }
}
