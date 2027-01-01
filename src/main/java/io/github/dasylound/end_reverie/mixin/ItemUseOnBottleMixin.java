package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.PlaceableBottles;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 玻璃瓶、药引、苍蓝生命药水等普通 Item：满足摆放条件（药水需 shift+右键）时摆放，并阻止客户端回退到 use。 */
@Mixin(Item.class)
public abstract class ItemUseOnBottleMixin {

    @Inject(method = "useOn", at = @At("RETURN"), cancellable = true)
    private void endReverie$placeBottleOnBlock(UseOnContext context,
                                               CallbackInfoReturnable<InteractionResult> cir) {
        PlaceableBottles.handleUseOnResult(context, cir);
    }
}
