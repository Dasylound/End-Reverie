package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndCityExpansion;
import io.github.dasylound.end_reverie.EndFungusFeature;
import io.github.dasylound.end_reverie.EndCityExpansionPiece;
import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.accessor.StructurePiecesBuilderAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

/** 在原版末地城生成后按原版模板规则继续扩建（宽塔大殿 + 原版桥/塔群），并追加地面大房屋与战利品容器。 */
@Mixin(EndCityStructure.class)
public abstract class EndCityStructureMixin {
    /** 末地城只生成在足够大的岛屿上，且避开外岛绯菌大区域。 */
    @Inject(method = "findGenerationPoint", at = @At("RETURN"), cancellable = true)
    private void endReverie$requireLargeCleanIsland(
            Structure.GenerationContext context,
            CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir) {
        Optional<Structure.GenerationStub> stub = cir.getReturnValue();
        if (stub.isEmpty()) return;
        BlockPos pos = stub.get().position();
        if (EndFungusFeature.isFungusIsland(context.seed(), context.chunkGenerator(),
                context.heightAccessor(), context.randomState(), pos.getX(), pos.getZ())) {
            cir.setReturnValue(Optional.empty());
            return;
        }
        int total = 0, solid = 0;
        for (int dx = -24; dx <= 24; dx += 4) {
            for (int dz = -24; dz <= 24; dz += 4) {
                if (dx * dx + dz * dz > 24 * 24) continue;
                total++;
                int h = context.chunkGenerator().getBaseHeight(
                    pos.getX() + dx, pos.getZ() + dz, Heightmap.Types.WORLD_SURFACE,
                    context.heightAccessor(), context.randomState());
                if (h >= 55) solid++;
            }
        }
        if (total == 0 || solid < total * 0.7) cir.setReturnValue(Optional.empty());
    }

    @Inject(method = "generatePieces", at = @At("RETURN"))
    private void endReverie$expandEndCity(
            StructurePiecesBuilder builder, BlockPos pos, Rotation rotation,
            Structure.GenerationContext context, CallbackInfo ci) {
        List<StructurePiece> pieces = ((StructurePiecesBuilderAccessor) builder).endReverie$getPieces();
        EndCityExpansion.ExpansionResult result = EndCityExpansion.expand(
            pieces, context.structureTemplateManager(), context.random());
        builder.addPiece(new EndCityExpansionPiece(
            EndReverie.END_CITY_EXPANSION.get(), pos, rotation, context.seed(),
            result == null ? null : result.lootSpots,
            result == null ? null : result.customPalace));
    }
}
