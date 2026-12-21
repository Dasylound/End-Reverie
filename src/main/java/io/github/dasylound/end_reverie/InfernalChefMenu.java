package io.github.dasylound.end_reverie;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * 炼狱厨子的菜单：逻辑完全照搬原版熔炉（熔炼配方、配方书），只是绑定自定义 MenuType，
 * 从而在客户端打开时挂上我们自己的 GUI 贴图，并替换输入/燃料槽以执行种类锁定。
 *
 * 原版 AbstractFurnaceMenu 的槽位只检查“是不是燃料”，不会调用容器 canPlaceItem，
 * 所以必须在这里覆盖 Slot.mayPlace，GUI 手动放入/Shift 转移/配方书才会被锁拦住。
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
        installLockedSlots(container);
    }

    /** 把原版熔炉的 0 号输入槽、1 号燃料槽替换为带锁定校验的槽。 */
    private void installLockedSlots(Container container) {
        this.slots.set(0, new Slot(container, 0, 56, 17) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return container instanceof InfernalChefBlockEntity be
                    ? be.matchesSlotLock(0, stack)
                    : super.mayPlace(stack);
            }
        });
        this.slots.set(1, new FurnaceFuelSlot(this, container, 1, 56, 53) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return super.mayPlace(stack)
                    && (!(container instanceof InfernalChefBlockEntity be) || be.matchesSlotLock(1, stack));
            }
        });
    }
}
