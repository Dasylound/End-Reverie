package io.github.dasylound.end_reverie;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * 炼狱厨子的菜单：逻辑完全照搬原版熔炉（熔炼配方、配方书），只是绑定自定义 MenuType，
 * 从而在客户端打开时挂上我们自己的 GUI 贴图。
 */
public class InfernalChefMenu extends AbstractFurnaceMenu {

    /** 客户端创建（无 BE 数据，用临时容器/数据）。 */
    public InfernalChefMenu(int containerId, Inventory inventory) {
        super(EndReverie.INFERNAL_CHEF_MENU.get(),
            RecipeType.SMELTING,
            RecipePropertySet.FURNACE_INPUT,
            RecipeBookType.FURNACE,
            containerId, inventory);
    }

    /** 服务端创建（带 BE 的容器与数据数组）。 */
    public InfernalChefMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(EndReverie.INFERNAL_CHEF_MENU.get(),
            RecipeType.SMELTING,
            RecipePropertySet.FURNACE_INPUT,
            RecipeBookType.FURNACE,
            containerId, inventory, container, data);
    }
}
