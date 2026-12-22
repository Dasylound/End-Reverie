package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.SilverGlintClient;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让带活跃银特质的物品显示附魔光效（即使它没有原版附魔）。
 * 原版 hasFoil() 只看 ENCHANTMENT_GLINT_OVERRIDE 组件或 Item.isFoil(stack)（有附魔）。
 * 银特质物品未必有原版附魔，这里补一个来源。
 */
@Mixin(ItemStack.class)
public abstract class SilverFoilMixin {

    @Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void endReverie$silverFoil(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (SilverGlintClient.isSilverActive(self)) {
            cir.setReturnValue(true);
        }
    }
}
