package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonPhaseCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 末影龙每 tick 的分阶段战斗逻辑入口（p1/p2 的龙威与龙牙），见 {@link DragonPhaseCombat}。 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonCombatTickMixin {

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void endReverie$combatTick(CallbackInfo ci) {
        EnderDragon self = (EnderDragon) (Object) this;
        if (self.level().isClientSide() || self.isDeadOrDying()) return;
        if (self.level() instanceof ServerLevel serverLevel) {
            DragonPhaseCombat.tickDragon(self, serverLevel);
        }
    }
}
