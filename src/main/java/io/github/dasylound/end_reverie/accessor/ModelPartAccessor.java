package io.github.dasylound.end_reverie.accessor;

import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.ModelPartChildrenMixin} 实现，
 * 供给原版末影龙头附加龙角时读取子部件表。
 *
 * 放在 mixin 包之外：mixin 包内的类不允许被直接引用，否则 Mixin 会抛 IllegalClassLoadError。
 */
public interface ModelPartAccessor {
    Map<String, ModelPart> endReverie$getChildren();
}
