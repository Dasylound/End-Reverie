package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.OceanPactEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 海洋庇护的“空手右键放巨浪”：在服务端实体交互执行完之后再判断结果。
 * 只有这次右键没有产生任何实际交互（返回 PASS，例如空手点僵尸、末影守卫等普通生物）才放巨浪；
 * 与村民交易、骑马/驴/羊驼、给驯服动物交互等有实际结果的交互不会触发。
 */
@Mixin(Player.class)
public abstract class EntityInteractWaveMixin {

    @Inject(method = "interactOn", at = @At("RETURN"))
    private void endReverie$waveOnUnconsumedEntityUse(Entity target, InteractionHand hand,
                                                      CallbackInfoReturnable<InteractionResult> cir) {
        if (hand != InteractionHand.MAIN_HAND) return;
        if (!((Object) this instanceof ServerPlayer player)) return;
        if (cir.getReturnValue() != InteractionResult.PASS) return;
        OceanPactEvents.tryCastFromServerInteraction(player, hand);
    }
}
