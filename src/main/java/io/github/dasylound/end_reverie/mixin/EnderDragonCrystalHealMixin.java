package io.github.dasylound.end_reverie.mixin;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 末影水晶回血能力翻倍：原版 checkCrystals 中每 10 tick 回 1.0 点生命，
 * 改为每 10 tick 回 2.0 点（每秒 2 → 4 点）。
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonCrystalHealMixin {

    @ModifyConstant(method = "checkCrystals", constant = @Constant(floatValue = 1.0F))
    private float endReverie$doubleCrystalHeal(float original) {
        return 2.0F;
    }
}
