package io.github.dasylound.end_reverie.accessor;

import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 访问 ModelPart 的子部件表，用于给原版末影龙头附加龙角。 */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {
    @Accessor("children")
    Map<String, ModelPart> endReverie$getChildren();
}
