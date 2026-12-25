package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.ModelPartAccessor;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 暴露 ModelPart 的子部件表，供末影龙角 Mixin 把龙角挂到 head 下。 */
@Mixin(ModelPart.class)
public abstract class ModelPartChildrenMixin implements ModelPartAccessor {

    @Shadow
    private Map<String, ModelPart> children;

    @Override
    public Map<String, ModelPart> endReverie$getChildren() {
        return this.children;
    }
}
