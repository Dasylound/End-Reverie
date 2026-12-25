package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndCityExpansionPiece;
import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在原版末地城生成后追加更大的宫殿、悬空房屋与地面大房屋。 */
@Mixin(EndCityStructure.class)
public abstract class EndCityStructureMixin {
    @Inject(method = "generatePieces", at = @At("RETURN"))
    private void endReverie$expandEndCity(
            StructurePiecesBuilder builder, BlockPos pos, Rotation rotation,
            Structure.GenerationContext context, CallbackInfo ci) {
        builder.addPiece(new EndCityExpansionPiece(
            EndReverie.END_CITY_EXPANSION.get(), pos, rotation, context.seed()));
    }
}
