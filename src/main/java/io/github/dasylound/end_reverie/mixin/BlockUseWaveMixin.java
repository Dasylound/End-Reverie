package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.OceanPactEvents;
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
 * 海洋庇护的“空手右键放巨浪”：在服务端方块交互执行完之后再判断结果。
 * 只有这次右键没有产生任何实际交互（返回 PASS，例如空手点石头、泥土、草方块等）才放巨浪；
 * 打开箱子/木桶/熔炉/工作台等界面、开关门/活板门/栅栏门、按按钮、拉杆等任何有效交互都不会触发。
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class BlockUseWaveMixin {

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void endReverie$waveOnUnconsumedBlockUse(ServerPlayer player, Level level, ItemStack stack,
                                                     InteractionHand hand, BlockHitResult hit,
                                                     CallbackInfoReturnable<InteractionResult> cir) {
        if (hand != InteractionHand.MAIN_HAND) return;
        if (cir.getReturnValue() != InteractionResult.PASS) return;
        OceanPactEvents.tryCastFromServerInteraction(player, hand);
    }
}
