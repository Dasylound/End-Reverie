package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.Accessories;
import io.github.dasylound.end_reverie.AccessoryContainer;
import io.github.dasylound.end_reverie.AccessorySlot;
import io.github.dasylound.end_reverie.AccessoryType;
import io.github.dasylound.end_reverie.accessor.AbstractContainerMenuAccessor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 玩家背包菜单追加 1 个饰品槽（项链）：
 * <ul>
 *   <li>构造结束时通过原版 {@code addSlot} 追加，保证 slots / lastSlots / remoteSlots 同步扩容；</li>
 *   <li>Shift 点击背包里的饰品时优先放入饰品槽（饰品槽已有物品时走原版逻辑移回背包）。</li>
 * </ul>
 * 饰品槽读写的是玩家装备表的 BODY 位（见 {@link AccessoryContainer}），不额外保存数据。
 */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void endReverie$addAccessorySlot(Inventory inventory, boolean active, Player owner, CallbackInfo ci) {
        // addSlot 声明在父类 AbstractContainerMenu 上，@Invoker 不能跨类查找，故由 AbstractContainerMenuMixin 暴露
        ((AbstractContainerMenuAccessor) (Object) this).endReverie$addSlot(new AccessorySlot(
            new AccessoryContainer(owner), 0, Accessories.SLOT_X, Accessories.SLOT_Y, AccessoryType.NECKLACE));
    }

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void endReverie$quickMoveAccessory(Player player, int slotIndex, CallbackInfoReturnable<ItemStack> cir) {
        if (slotIndex == Accessories.SLOT_INDEX) return;
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (slotIndex < 0 || slotIndex >= menu.slots.size()) return;
        Slot from = menu.getSlot(slotIndex);
        ItemStack stack = from.getItem();
        if (stack.isEmpty() || !Accessories.isAccessory(stack)) return;
        Slot accessorySlot = menu.getSlot(Accessories.SLOT_INDEX);
        if (accessorySlot.hasItem()) return;
        ItemStack remainder = accessorySlot.safeInsert(stack);
        from.setChanged();
        cir.setReturnValue(remainder);
    }
}
