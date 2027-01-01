package io.github.dasylound.end_reverie.accessor;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.AbstractFurnaceMixin} 实现，
 * 暴露 {@code AbstractFurnaceBlockEntity.litTimeRemaining}（包级私有字段，
 * 表示高炉当前剩余燃烧时间）。
 *
 * 银质电池手持充电时需要抽走高炉正在燃烧的剩余燃料时间。
 * 放在 mixin 包之外：mixin 包内的类不允许被直接引用，否则 Mixin 会抛 IllegalClassLoadError。
 */
public interface AbstractFurnaceAccessor {
    int endReverie$getLitTimeRemaining();

    void endReverie$setLitTimeRemaining(int value);
}
