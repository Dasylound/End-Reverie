package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.RichSoilBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 给作物生长速度补上良田加成。
 * 原版只认 Blocks.FARMLAND，良田不在其中，所以这里把漏掉的贡献补回去。
 * 良田 moisture=7：正下方 +4，周围每格 +1；湿档 +3/+0.75；干档 +1/+0.25。
 */
@Mixin(CropBlock.class)
public abstract class CropBlockMixin {

    @Inject(method = "getGrowthSpeed", at = @At("RETURN"), cancellable = true)
    private static void endReverie$richSoilGrowth(
            Block crop, BlockGetter level, BlockPos pos,
            CallbackInfoReturnable<Float> cir) {
        float bonus = 0.0F;
        BlockPos below = pos.below();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockState state = level.getBlockState(below.offset(dx, 0, dz));
                if (state.getBlock() instanceof RichSoilBlock) {
                    int moisture = state.getValue(FarmBlock.MOISTURE);
                    float value;
                    if (moisture >= 7) {
                        value = 4.0F;
                    } else if (moisture >= 4) {
                        value = 3.0F;
                    } else {
                        value = 1.0F;
                    }
                    if (dx != 0 || dz != 0) {
                        value /= 4.0F;
                    }
                    bonus += value;
                }
            }
        }

        cir.setReturnValue(cir.getReturnValue() + bonus);
    }
}
