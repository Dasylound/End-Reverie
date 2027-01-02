package io.github.dasylound.end_reverie.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 生物索敌守门：任何生物（含模组新增生物）都不能把创造模式 / 旁观模式的玩家设为攻击目标。
 * 原版 AI 目标本身就会经 canBeSeenAsEnemy 把创造玩家排除，这里兜住的是各模组生物
 * 自己调用 {@code setTarget(...)}（受击反击、首领激怒、仆从指派等）绕过判定、把创造玩家锁成目标的情况。
 */
@Mixin(Mob.class)
public abstract class MobTargetModeMixin {

    @Shadow
    private LivingEntity target;

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void endReverie$ignoreProtectedPlayers(LivingEntity newTarget, CallbackInfo ci) {
        if (newTarget instanceof Player player && (player.isCreative() || player.isSpectator())) {
            this.target = null;
            ci.cancel();
        }
    }
}
