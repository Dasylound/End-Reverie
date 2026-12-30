package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.SnowLine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 给主世界加高山雪线下限：低于 {@link SnowLine#lineAt(int, int)} 时把群系温度抬到冰点以上，
 * 这样积雪/结冰/降水判定（coldEnoughToSnow、shouldFreeze、getPrecipitationAt 都走 getTemperature）
 * 统一只在雪线以上生效。永久冰冻低地群系（雪原/冰刺/雪滩/雪针叶林/冻洋）不受影响。
 */
@Mixin(Biome.class)
public abstract class BiomeSnowLineMixin {

    @Inject(method = "getHeightAdjustedTemperature(Lnet/minecraft/core/BlockPos;I)F", at = @At("RETURN"), cancellable = true)
    private void endReverie$snowLine(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
        if (!SnowLine.isBelowSnowLine(pos)) return;
        Biome self = (Biome) (Object) this;
        Boolean lowland = SnowLine.isLowlandSnow(self);
        if (lowland == null || lowland) return;
        float temp = cir.getReturnValueF();
        if (temp < 0.1505F) cir.setReturnValue(0.1505F);
    }
}
