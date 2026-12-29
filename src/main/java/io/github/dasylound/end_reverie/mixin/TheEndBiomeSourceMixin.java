package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.PrimordialFungusBiome;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.Stream;

/**
 * 让末地外岛按整岛 1/3 概率使用自定义「原始绯菌群系」。
 * 主岛范围（原版 the_end 保护区）保持原版群系；岛划分与 EndFungusFeature 共用 PrimordialFungusBiome。
 */
@Mixin(TheEndBiomeSource.class)
public abstract class TheEndBiomeSourceMixin {

    @Inject(method = "create", at = @At("HEAD"))
    private static void endReverie$captureHolder(HolderGetter<Biome> getter,
                                                 CallbackInfoReturnable<TheEndBiomeSource> cir) {
        PrimordialFungusBiome.capture(getter);
    }

    @Inject(method = "collectPossibleBiomes", at = @At("RETURN"), cancellable = true)
    private void endReverie$addFungusBiome(CallbackInfoReturnable<Stream<Holder<Biome>>> cir) {
        Holder<Biome> fungus = PrimordialFungusBiome.biomeHolder();
        if (fungus == null) return;
        cir.setReturnValue(Stream.concat(cir.getReturnValue(), Stream.of(fungus)));
    }

    @Inject(method = "getNoiseBiome", at = @At("HEAD"), cancellable = true)
    private void endReverie$primordialFungus(int x, int y, int z, Climate.Sampler sampler,
                                             CallbackInfoReturnable<Holder<Biome>> cir) {
        // 原版主岛保护区：section 坐标平方和 <= 4096
        int blockX = x << 2;
        int blockZ = z << 2;
        int secX = blockX >> 4;
        int secZ = blockZ >> 4;
        if ((long) secX * secX + (long) secZ * secZ <= 4096L) return;

        long seed = PrimordialFungusBiome.currentSeed();
        if (seed == PrimordialFungusBiome.NO_SEED) return;
        // quart 坐标正好就是 4 格网格坐标
        if (!PrimordialFungusBiome.isSelected(seed, sampler.erosion(), x, z)) return;
        Holder<Biome> fungus = PrimordialFungusBiome.biomeHolder();
        if (fungus != null) cir.setReturnValue(fungus);
    }
}
