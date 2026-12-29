package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.ThickPotionBrewing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 晶影泪炼制浓稠药水完成时固定爆炸：
 * 在 BrewingStandBlockEntity.doBrew(Level, BlockPos, NonNullList) 的 HEAD 记录本次炼成的浓稠药水数量，
 * 在 RETURN 按「每 1 瓶浓稠药水 0.4 倍末影水晶爆炸」触发爆炸。
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class ThickBrewExplosionMixin {

    @Inject(method = "doBrew", at = @At("HEAD"))
    private static void endReverie$captureThickPotionCount(Level level, BlockPos pos,
                                                           NonNullList<ItemStack> items, CallbackInfo ci) {
        ThickPotionBrewing.onBrewStart(items);
    }

    @Inject(method = "doBrew", at = @At("RETURN"))
    private static void endReverie$explodeAfterThickBrew(Level level, BlockPos pos,
                                                         NonNullList<ItemStack> items, CallbackInfo ci) {
        ThickPotionBrewing.onBrewFinished(level, pos);
    }
}
