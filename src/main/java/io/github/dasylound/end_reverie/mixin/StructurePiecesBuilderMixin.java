package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.StructurePiecesBuilderAccessor;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 暴露 StructurePiecesBuilder 的片段列表，原版没有 getter。 */
@Mixin(StructurePiecesBuilder.class)
public abstract class StructurePiecesBuilderMixin implements StructurePiecesBuilderAccessor {

    @Shadow
    private List<StructurePiece> pieces;

    @Override
    public List<StructurePiece> endReverie$getPieces() {
        return this.pieces;
    }
}
