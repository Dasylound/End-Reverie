package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.ShadowBrewFuel;
import io.github.dasylound.end_reverie.accessor.BrewingStandAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 影化粉只能酿造本模组药水：材料归属与燃料种类不匹配时整次 serverTick 不执行，
 * 既不消耗燃料也不开始 brewTime。烈焰粉 + 原版药水材料的组合完全不拦截。
 * 材料白名单见 data/end_reverie/tags/item/shadow_fuel_ingredients.json。
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandFuelMixin implements BrewingStandAccessor {

    @Shadow private int fuel;
    @Shadow private int brewTime;

    @Override
    public int endReverie$getFuel() {
        return this.fuel;
    }

    @Override
    public int endReverie$getBrewTime() {
        return this.brewTime;
    }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void endReverie$requireShadowPowderFuel(Level level, BlockPos pos, BlockState state,
                                                           BrewingStandBlockEntity stand, CallbackInfo ci) {
        if (stand instanceof BrewingStandAccessor accessor
            && ShadowBrewFuel.shouldBlockTick(stand, accessor.endReverie$getFuel(), accessor.endReverie$getBrewTime())) {
            ci.cancel();
        }
    }
}
