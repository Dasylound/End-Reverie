package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.PlaceableBottles;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 玻璃瓶 / 药水 / 药引 / 瓶装末影精灵「右键放置在方块上」。
 * 只在原版方块与物品交互都返回 PASS 时接管，确保箱子、酿造台、工作台、门、床等交互不受影响，
 * 且对空气右键仍可正常喝药或放出末影精灵。
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class PlaceableBottleUseMixin {

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void endReverie$placeBottleOnBlock(ServerPlayer player, Level level, ItemStack stack,
                                               InteractionHand hand, BlockHitResult hit,
                                               CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue() != InteractionResult.PASS) return;
        InteractionResult result = PlaceableBottles.tryPlace(player, hand, hit);
        if (result.consumesAction()) {
            cir.setReturnValue(result);
        }
    }
}
