package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.StructureTemplateAccessor;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 暴露模板调色板，供末地城扩建按真实方块判定交错是否重叠。 */
@Mixin(StructureTemplate.class)
public abstract class StructureTemplateMixin implements StructureTemplateAccessor {
    @Shadow
    private List<StructureTemplate.Palette> palettes;

    @Override
    public List<StructureTemplate.Palette> endReverie$getPalettes() {
        return palettes;
    }
}
