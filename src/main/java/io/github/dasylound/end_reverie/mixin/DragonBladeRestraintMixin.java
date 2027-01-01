package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.FinalBladeEvents;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 「龙刃和鸣」对玩家攻击者的禁操作：挡下移动、使用物品、放置/破坏与实体交互包。
 * <p>只拦客户端主动输入，不拦实体 tick / 效果倒计时 / 击退与重力；怪物与末影龙由
 * {@code setNoAi(true)} 走原版 AI 冻结，双端统一实现「2 秒内无法进行任何操作」。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class DragonBladeRestraintMixin {

    @Shadow public ServerPlayer player;

    private boolean endReverie$resonanceStunned() {
        return player.hasEffect(EndReverie.FINAL_BLADE_RESONANCE.getHolder().orElseThrow());
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void endReverie$blockMove(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (endReverie$resonanceStunned()) ci.cancel();
    }

    @Inject(method = "handleUseItem", at = @At("HEAD"), cancellable = true)
    private void endReverie$blockUseItem(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (endReverie$resonanceStunned()) ci.cancel();
    }

    @Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
    private void endReverie$blockUseItemOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (endReverie$resonanceStunned()) ci.cancel();
    }

    @Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
    private void endReverie$blockInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (endReverie$resonanceStunned()) ci.cancel();
    }

    /** 复活后右键地刺 → 再次左键：大范围前斩并腰斩地刺（即使挥空也生效）。 */
    @Inject(method = "handleAnimate", at = @At("HEAD"))
    private void endReverie$leftClickCleave(ServerboundSwingPacket packet, CallbackInfo ci) {
        if (packet.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
            FinalBladeEvents.onLeftClickSwing(player);
        }
    }
}
