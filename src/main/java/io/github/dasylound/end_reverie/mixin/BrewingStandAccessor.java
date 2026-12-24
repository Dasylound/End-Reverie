package io.github.dasylound.end_reverie.mixin;

/**
 * 由 {@link BrewingStandFuelMixin} 实现，供 static 的 serverTick 注入处理器
 * 读取酿造台的内部进度 / 剩余燃料次数（原版这两个字段没有公开 getter）。
 */
public interface BrewingStandAccessor {
    int endReverie$getFuel();

    int endReverie$getBrewTime();
}
