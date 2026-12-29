package io.github.dasylound.end_reverie.accessor;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.StructureTemplateMixin} 实现，
 * 供末地城扩建读取模板的实际方块调色板做真实方块重叠检测。
 */
public interface StructureTemplateAccessor {
    List<StructureTemplate.Palette> endReverie$getPalettes();
}
