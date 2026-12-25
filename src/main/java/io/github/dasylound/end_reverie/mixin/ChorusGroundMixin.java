package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.CrimsonFungusStoneBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 让紫颂果树/紫颂花把绯菌岩（绯菌地表标签）视作末地石，可以正常生长。 */
@Mixin({ChorusPlantBlock.class, ChorusFlowerBlock.class})
public abstract class ChorusGroundMixin {
    @Inject(method = "canSurvive", at = @At("RETURN"), cancellable = true)
    private void endReverie$allowFungusGround(
            BlockState state, LevelReader level, BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && CrimsonFungusStoneBlock.isFungusGround(level.getBlockState(pos.below()))) {
            cir.setReturnValue(true);
        }
    }
}
