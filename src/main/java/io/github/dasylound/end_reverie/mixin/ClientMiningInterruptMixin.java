package io.github.dasylound.end_reverie.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端侧「龙威打断挖掘」：服务端在龙威随机到「打断挖掘」时会给挖掘者自己发一条
 * 进度为 -1 的破坏方块包，收到后立即中止本地挖掘进度。
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientMiningInterruptMixin {

    @Inject(method = "handleBlockDestruction", at = @At("TAIL"))
    private void endReverie$stopMiningOnDragonAura(ClientboundBlockDestructionPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return;
        if (packet.getId() != mc.player.getId()) return;
        if (packet.getProgress() >= 0) return;
        mc.gameMode.stopDestroyBlock();
    }
}
