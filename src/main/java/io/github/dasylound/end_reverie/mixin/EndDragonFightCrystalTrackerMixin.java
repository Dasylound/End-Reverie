package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndDragonEncounterRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 记录每个被击破的末影水晶坐标，供第一只末影守卫死亡时复原。
 * 坐标保存在末影龙的持久数据中，退出重进存档不丢失。
 */
@Mixin(EndDragonFight.class)
public abstract class EndDragonFightCrystalTrackerMixin {

    @Inject(method = "onCrystalDestroyed", at = @At("HEAD"))
    private void endReverie$recordBrokenCrystal(EndCrystal crystal, DamageSource source, CallbackInfo ci) {
        if (!(crystal.level() instanceof ServerLevel level)) return;
        EndDragonEncounterRules.recordBrokenCrystal(level, crystal);
    }
}
