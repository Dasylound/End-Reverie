package io.github.dasylound.end_reverie.mixin;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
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
 */
@Mixin(OverworldBiomeBuilder.class)
public abstract class OverworldBiomeBuilderMixin {

    public static final ResourceKey<Biome> CAIN_GRAVEYARD =
        ResourceKey.create(Registries.BIOME,
            Identifier.fromNamespaceAndPath("end_reverie", "cain_graveyard"));

    @Inject(method = "addBiomes", at = @At("TAIL"))
    private void endReverie$addCainGraveyard(
            Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> consumer,
            CallbackInfo ci) {
        consumer.accept(Pair.of(
            Climate.parameters(
                Climate.Parameter.span(-0.40F, 0.40F),   // temperature 温和
                Climate.Parameter.span(-0.40F, 0.40F),   // humidity 中等
                Climate.Parameter.span(0.40F, 1.00F),    // continentalness 内陆
                Climate.Parameter.span(-1.00F, -0.55F),  // erosion 低侵蚀 -> 崎岖山地
                Climate.Parameter.span(0.00F, 1.00F),    // depth 高海拔
                Climate.Parameter.span(-0.30F, 0.30F),   // weirdness
                0.0F                                      // offset
            ),
            CAIN_GRAVEYARD
        ));
    }
}
