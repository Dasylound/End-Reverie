package io.github.dasylound.end_reverie.accessor;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

/**
 * 由 {@link io.github.dasylound.end_reverie.mixin.StructurePiecesBuilderMixin} 实现，
 * 供末地城扩建读取已生成的原版结构片段列表做碰撞检测与继续扩建。
 *
 * 放在 mixin 包之外：mixin 包内的类不允许被直接引用，否则 Mixin 会抛 IllegalClassLoadError。
 */
public interface StructurePiecesBuilderAccessor {
    List<StructurePiece> endReverie$getPieces();
}
