package io.github.dasylound.end_reverie.accessor;

import net.minecraft.world.inventory.Slot;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.AbstractContainerMenuMixin} 实现，
 * 暴露 {@code AbstractContainerMenu.addSlot(Slot)}（protected 且未在 InventoryMenu 中重写，
 * Mixin 的 @Invoker 只会查找目标类自身声明的方法，所以必须直接 mixin 到声明类上）。
 *
 * 放在 mixin 包之外：mixin 包内的类不允许被直接引用，否则 Mixin 会抛 IllegalClassLoadError。
 */
public interface AbstractContainerMenuAccessor {
    Slot endReverie$addSlot(Slot slot);
}
