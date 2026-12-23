package io.github.dasylound.end_reverie.mixin;

import com.mojang.datafixers.util.Pair;
import io.github.dasylound.end_reverie.CainGraveyard;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * 把「该隐墓地」群系注入主世界气候参数列表，落在山地高海拔、低侵蚀（崎岖）区域。
 * 地形起伏由原版噪声密度函数决定，与山地一致，因此墓地天然是山地地貌。
 *
 * depth 只取地表两个离散点 0.0 / 1.0（与原版所有地表群系一致），
 * 不覆盖 0.2~0.9 的地下深度区间，避免该隐墓地出现在地下与矿洞中。
 */
@Mixin(OverworldBiomeBuilder.class)
public abstract class OverworldBiomeBuilderMixin {

    @Inject(method = "addBiomes", at = @At("TAIL"))
    private void endReverie$addCainGraveyard(
            Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> consumer,
            CallbackInfo ci) {
        for (float depth : new float[]{0.0F, 1.0F}) {
            consumer.accept(Pair.of(
                Climate.parameters(
                    Climate.Parameter.span(-0.40F, 0.40F),   // temperature 温和
                    Climate.Parameter.span(-0.40F, 0.40F),   // humidity 中等
                    Climate.Parameter.span(0.40F, 1.00F),    // continentalness 内陆
                    Climate.Parameter.span(-1.00F, -0.55F),  // erosion 低侵蚀 -> 崎岖山地
                    Climate.Parameter.point(depth),          // depth 仅地表，不延伸到地下
                    Climate.Parameter.span(-0.30F, 0.30F),   // weirdness
                    0.0F                                      // offset
                ),
                CainGraveyard.BIOME_KEY
            ));
        }
    }
}
