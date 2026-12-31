package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.AbstractContainerMenuAccessor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 暴露 {@code AbstractContainerMenu.addSlot(Slot)}（protected），供 {@link InventoryMenuMixin}
 * 在背包菜单构造结束时追加饰品槽，从而走原版扩容逻辑（slots / lastSlots / remoteSlots 同步增加）。
 */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin implements AbstractContainerMenuAccessor {

    @Override
    @Invoker("addSlot")
    public abstract Slot endReverie$addSlot(Slot slot);
}
