package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.FormattedCleaveNetwork;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 格式化裁世之刃「左键裂痕区域 → 天裂灌浆」客户端触发：
 * 主手持格式化裁世之刃时，每次左键按下都向服务端发一个空载荷请求，
 * 服务端校验确有已劈成且未灌浆的裂痕后才执行（无裂痕时是空操作）。
 */
@Mixin(Minecraft.class)
public abstract class FormattedCleaveInputMixin {

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void endReverie$formattedIgniteRequest(CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.player == null) return;
        if (!mc.player.getMainHandItem().is(EndReverie.FORMATTED_CLEAVE_BLADE.get())) return;
        FormattedCleaveNetwork.sendIgniteRequest();
    }
}
