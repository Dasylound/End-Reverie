package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.SnowLine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 给主世界加高山雪线：按 {@link SnowLine#adjust(BlockPos, float, boolean)} 把温度平滑拉向全局雪线曲线。
 * 积雪/结冰/降水判定（coldEnoughToSnow、shouldFreeze、getPrecipitationAt）以及地表规则里的
 * {@code minecraft:temperature} 条件都走 getHeightAdjustedTemperature，因此统一生效。
 * 低海拔原版地形（含原有雪坡/雪林/针叶林/风袭丘陵积雪）温度不变；永久冰冻低地群系也不变。
 */
@Mixin(Biome.class)
public abstract class BiomeSnowLineMixin {

    @Inject(method = "getHeightAdjustedTemperature(Lnet/minecraft/core/BlockPos;I)F", at = @At("RETURN"), cancellable = true)
    private void endReverie$snowLine(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
        Biome self = (Biome) (Object) this;
        Boolean lowland = SnowLine.isLowlandSnow(self);
        if (lowland == null || lowland) return;
        float vanilla = cir.getReturnValueF();
        float adjusted = SnowLine.adjust(pos, vanilla, false);
        if (adjusted != vanilla) cir.setReturnValue(adjusted);
    }
}
