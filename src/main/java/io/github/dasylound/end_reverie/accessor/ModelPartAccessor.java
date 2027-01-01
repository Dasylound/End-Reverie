package io.github.dasylound.end_reverie.accessor;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.ModelPartChildrenMixin} 实现：
 * 读取 ModelPart 的子部件表与方块表，供末影龙龙角挂接与「一分为二」尸体渲染遍历模型使用。
 *
 * 放在 mixin 包之外：mixin 包内的类不允许被直接引用，否则 Mixin 会抛 IllegalClassLoadError。
 */
public interface ModelPartAccessor {
    Map<String, ModelPart> endReverie$getChildren();

    List<ModelPart.Cube> endReverie$getCubes();
}
