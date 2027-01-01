package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonPhaseCombat;
import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端侧「龙威打断挖掘」：收到末影龙龙威附加的 debuff 包（虚弱 / 缓慢 / 脆化，1 级 5 秒）时，
 * 立即中止本地的挖掘进度，避免继续挖下去。
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientMiningInterruptMixin {

    @Inject(method = "handleUpdateMobEffect", at = @At("TAIL"))
    private void endReverie$stopMiningOnDragonAura(ClientboundUpdateMobEffectPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return;
        if (packet.getEntityId() != mc.player.getId()) return;
        if (packet.getEffectDurationTicks() != DragonPhaseCombat.AURA_DURATION_TICKS) return;
        if (packet.getEffectAmplifier() != DragonPhaseCombat.AURA_AMPLIFIER) return;

        MobEffect effect = packet.getEffect().value();
        if (effect == MobEffects.WEAKNESS.value()
            || effect == MobEffects.SLOWNESS.value()
            || effect == EndReverie.BRITTLE.get()) {
            mc.gameMode.stopDestroyBlock();
        }
    }
}
