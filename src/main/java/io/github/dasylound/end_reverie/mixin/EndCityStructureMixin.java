package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndCityExpansion;
import io.github.dasylound.end_reverie.EndCityExpansionPiece;
import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.accessor.StructurePiecesBuilderAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** 在原版末地城生成后按原版模板规则继续扩建（宽塔大殿 + 原版桥/塔群），并追加地面大房屋与战利品容器。 */
@Mixin(EndCityStructure.class)
public abstract class EndCityStructureMixin {
    @Inject(method = "generatePieces", at = @At("RETURN"))
    private void endReverie$expandEndCity(
            StructurePiecesBuilder builder, BlockPos pos, Rotation rotation,
            Structure.GenerationContext context, CallbackInfo ci) {
        List<StructurePiece> pieces = ((StructurePiecesBuilderAccessor) builder).endReverie$getPieces();
        EndCityExpansion.ExpansionResult result = EndCityExpansion.expand(
            pieces, context.structureTemplateManager(), context.random());
        builder.addPiece(new EndCityExpansionPiece(
            EndReverie.END_CITY_EXPANSION.get(), pos, rotation, context.seed(),
            result == null ? null : result.lootSpots));
    }
}
