package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.CainGraveyard;
import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 在地表规则最前面加一条：该隐墓地群系、且位于地表第一层（ON_FLOOR，即草方块那一层）
 * 时铺灰黑墓土。只覆地表顶层，地下仍是石头/深板岩，与山地地形一致；其他群系不受影响。
 */
@Mixin(NoiseGeneratorSettings.class)
public abstract class SurfaceRuleMixin {

    @Inject(method = "surfaceRule", at = @At("RETURN"), cancellable = true)
    private void endReverie$cainSoilSurface(CallbackInfoReturnable<SurfaceRules.RuleSource> cir) {
        SurfaceRules.RuleSource original = cir.getReturnValue();
        BlockState cainSoil = EndReverie.CAIN_SOIL.get().defaultBlockState();
        SurfaceRules.RuleSource cainRule = SurfaceRules.ifTrue(
            SurfaceRules.isBiome(CainGraveyard.BIOME_KEY),
            SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, SurfaceRules.state(cainSoil))
        );
        cir.setReturnValue(SurfaceRules.sequence(cainRule, original));
    }
}
