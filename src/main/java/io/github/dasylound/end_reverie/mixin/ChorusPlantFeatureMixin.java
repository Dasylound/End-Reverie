package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.CrimsonFungusStoneBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ChorusPlantFeature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 让原版紫颂果树自然生成的地面判定也接受绯菌岩。 */
@Mixin(ChorusPlantFeature.class)
public abstract class ChorusPlantFeatureMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void endReverie$allowFungusGround(
            FeaturePlaceContext<NoneFeatureConfiguration> context,
            CallbackInfoReturnable<Boolean> cir) {
        WorldGenLevel level = context.level();
        BlockPos pos = context.origin();
        if (level.isEmptyBlock(pos)) {
            BlockState below = level.getBlockState(pos.below());
            if (below.is(Blocks.END_STONE) || CrimsonFungusStoneBlock.isFungusGround(below)) {
                ChorusFlowerBlock.generatePlant(level, pos, context.random(), 8);
                cir.setReturnValue(true);
                return;
            }
        }
        cir.setReturnValue(false);
    }
}
