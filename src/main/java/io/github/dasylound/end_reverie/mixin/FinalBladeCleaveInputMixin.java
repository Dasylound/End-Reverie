package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.FinalBladeEvents;
import io.github.dasylound.end_reverie.FinalBladeNetwork;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 「右键放刺 → 再次左键」的大范围一刀斩碎（常驻）客户端触发。
 * <p>只在最近 5 秒内按过右键且主手持裁世之刃时启动腰斩动画，并向服务端发送专用请求包
 * （原先依赖挥臂包，对空气左键会丢包导致斩不下去）；服务端仍为唯一权威裁决。
 */
@Mixin(Minecraft.class)
public abstract class FinalBladeCleaveInputMixin {

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void endReverie$triggerCleavePose(CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.player == null) return;
        if (!mc.player.getMainHandItem().is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return;
        if (!FinalBladeEvents.clientCleaveWindowActive()) return;
        FinalBladeEvents.onClientAttackPressed();
        FinalBladeNetwork.sendCleaveRequest();
    }
}
