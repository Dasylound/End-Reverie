package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.CalamityAmuletCombat;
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
 * 服务端方块交互的权威结果：只要原版 useItemOn 真正消费了这次右键（打开 GUI、拉杆、门等），
 * 就标记该玩家刚发生交互，让护符跳过同一按键附带的纵向斩击请求。
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeUseItemOnMixin {

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void endReverie$markAmuletInteraction(ServerPlayer player, Level level, ItemStack stack,
                                                  InteractionHand hand, BlockHitResult hit,
                                                  CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue().consumesAction()) {
            CalamityAmuletCombat.markBlockInteraction(player);
        }
    }
}
