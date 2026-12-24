package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.AzureBrewFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 苍蓝生命药水（粗制药水 + 都蓝眼眸）只认影化粉作燃料：
 * 材料槽是都蓝眼眸而最近燃料为烈焰粉/其它时，整次 serverTick 不执行，
 * 于是既不消耗燃料也不开始 brewTime，烈焰粉点不着这锅药水。
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandFuelMixin {

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void endReverie$requireShadowPowderFuel(Level level, BlockPos pos, BlockState state,
                                                           BrewingStandBlockEntity stand, CallbackInfo ci) {
        if (AzureBrewFuel.shouldBlockTick(stand)) {
            ci.cancel();
        }
    }
}
