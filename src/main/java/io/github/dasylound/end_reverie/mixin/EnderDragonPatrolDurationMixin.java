package io.github.dasylound.end_reverie.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonDeathPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonHoldingPatternPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonTakeoffPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 祭坛末影水晶全部存活时，末影龙保持盘旋巡游：不进攻（扫射/俯冲）、不降落，
 * 必须拆掉至少一颗水晶后才恢复正常阶段切换。
 * 拆掉水晶后的降落节奏由 {@link DragonHoldingPatternLandingChanceMixin} 的每圈概率翻倍控制。
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonPatrolDurationMixin {

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void endReverie$holdWhileCrystalsFull(CallbackInfo ci) {
        EnderDragon self = (EnderDragon) (Object) this;
        Level level = self.level();
        if (level.isClientSide() || self.isDeadOrDying() || !(level instanceof ServerLevel serverLevel)) return;

        EndDragonFight fight = self.getDragonFight();
        if (fight == null) return;
        int totalCrystals = SpikeFeature.getSpikesForLevel(serverLevel).size();
        if (totalCrystals <= 0 || fight.getCrystalsAlive() < totalCrystals) return;

        DragonPhaseInstance phase = self.getPhaseManager().getCurrentPhase();
        if (!(phase instanceof DragonHoldingPatternPhase)
            && !(phase instanceof DragonTakeoffPhase)
            && !(phase instanceof DragonDeathPhase)) {
            self.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
        }
    }
}
