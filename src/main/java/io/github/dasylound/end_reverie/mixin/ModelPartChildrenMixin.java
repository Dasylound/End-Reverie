package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.ModelPartAccessor;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 暴露 ModelPart 的子部件表与方块表：末影龙角挂接、以及「一分为二」尸体渲染逐块裁剪模型。 */
@Mixin(ModelPart.class)
public abstract class ModelPartChildrenMixin implements ModelPartAccessor {

    @Shadow
    private Map<String, ModelPart> children;

    @Shadow
    private List<ModelPart.Cube> cubes;

    @Override
    public Map<String, ModelPart> endReverie$getChildren() {
        return this.children;
    }

    @Override
    public List<ModelPart.Cube> endReverie$getCubes() {
        return this.cubes;
    }
}
