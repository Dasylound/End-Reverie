package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.PlaceableBottles;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 原版药水/喷溅药水/滞留药水：shift+右键方块时摆放，并阻止客户端回退到喝药/投掷；非 shift 右键保持原版行为。 */
@Mixin(PotionItem.class)
public abstract class PotionUseOnBottleMixin {

    @Inject(method = "useOn", at = @At("RETURN"), cancellable = true)
    private void endReverie$placePotionOnBlock(UseOnContext context,
                                               CallbackInfoReturnable<InteractionResult> cir) {
        PlaceableBottles.handleUseOnResult(context, cir);
    }
}
