package io.github.dasylound.end_reverie.accessor;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.BrewingStandFuelMixin} 实现，供 static 的 serverTick 注入处理器
 * 读取酿造台的内部进度 / 剩余燃料次数（原版这两个字段没有公开 getter）。
 *
 * 放在 mixin 包之外：mixin 包内的类不允许被直接引用，否则 Mixin 会抛 IllegalClassLoadError。
 */
public interface BrewingStandAccessor {
    int endReverie$getFuel();

    int endReverie$getBrewTime();
}
