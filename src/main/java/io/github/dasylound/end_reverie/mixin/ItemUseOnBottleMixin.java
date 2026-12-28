package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.PlaceableBottles;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 玻璃瓶与药引等普通 Item：右键方块时直接摆放，并阻止客户端回退到 use。 */
@Mixin(Item.class)
public abstract class ItemUseOnBottleMixin {

    @Inject(method = "useOn", at = @At("RETURN"), cancellable = true)
    private void endReverie$placeBottleOnBlock(UseOnContext context,
                                               CallbackInfoReturnable<InteractionResult> cir) {
        PlaceableBottles.handleUseOnResult(context, cir);
    }
}
