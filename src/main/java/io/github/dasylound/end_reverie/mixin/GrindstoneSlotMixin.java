package io.github.dasylound.end_reverie.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 放行骨头和燧石进入砂轮的两个输入槽。
 * GrindstoneMenu 的两个输入槽是匿名内部类 GrindstoneMenu$2 / $3，
 * 它们原本只接受「可损坏 / 附魔 / 可研磨」的物品，
 * 骨头和燧石都不满足，所以这里额外放行这两种物品。
 */
@Mixin(targets = {
        "net.minecraft.world.inventory.GrindstoneMenu$2",
        "net.minecraft.world.inventory.GrindstoneMenu$3"
})
public abstract class GrindstoneSlotMixin {

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void endReverie$allowBoneAndFlint(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.getItem() == Items.BONE || stack.getItem() == Items.FLINT) {
            cir.setReturnValue(true);
        }
    }
}
