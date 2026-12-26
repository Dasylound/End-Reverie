package io.github.dasylound.end_reverie.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonHoldingPatternPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonDeathPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonTakeoffPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 缩短末影龙在天上盘旋巡游（HOLDING_PATTERN）的持续时间。
 * 原版只在走完一圈路径时按概率切出进攻，水晶多或玩家远时几乎一直转圈；
 * 本 Mixin 给盘旋加 80 tick（4 秒）硬上限：到时立即俯冲 96 格内最近玩家，
 * 若附近无玩家则切降落接近，回到地面战斗节奏。
 * 例外：祭坛末影水晶全部存活（数量满）时不遵守巡游限时，龙持续盘旋不下来，
 * 必须拆掉至少一颗水晶后限时才生效。不改动原版阶段切换与龙息频率。
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonPatrolDurationMixin {

    private static final int MAX_PATROL_TICKS = 80;
    private static final double ENGAGE_RANGE_SQ = 96.0D * 96.0D;

    @Unique
    private int endReverie$patrolTicks;

    @Unique
    private boolean endReverie$wasHoldingPattern;

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void endReverie$limitPatrolDuration(CallbackInfo ci) {
        EnderDragon self = (EnderDragon) (Object) this;
        Level level = self.level();
        if (level.isClientSide() || self.isDeadOrDying() || !(level instanceof ServerLevel serverLevel)) return;

        // 水晶数量满时无视巡游限时，并拦住俯冲/降落，龙一直盘旋不下来，直到玩家拆掉水晶
        EndDragonFight fight = self.getDragonFight();
        boolean crystalsFull = false;
        if (fight != null) {
            int totalCrystals = SpikeFeature.getSpikesForLevel(serverLevel).size();
            crystalsFull = totalCrystals > 0 && fight.getCrystalsAlive() >= totalCrystals;
        }

        DragonPhaseInstance phase = self.getPhaseManager().getCurrentPhase();
        if (crystalsFull) {
            this.endReverie$patrolTicks = 0;
            this.endReverie$wasHoldingPattern = true;
            if (!(phase instanceof DragonHoldingPatternPhase)
                && !(phase instanceof DragonTakeoffPhase)
                && !(phase instanceof DragonDeathPhase)) {
                self.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
            }
            return;
        }

        if (!(phase instanceof DragonHoldingPatternPhase)) {
            if (this.endReverie$wasHoldingPattern) {
                this.endReverie$patrolTicks = 0;
                this.endReverie$wasHoldingPattern = false;
            }
            return;
        }

        this.endReverie$wasHoldingPattern = true;
        if (++this.endReverie$patrolTicks < MAX_PATROL_TICKS) return;
        this.endReverie$patrolTicks = 0;

        ServerPlayer target = null;
        double bestDistSq = ENGAGE_RANGE_SQ;
        for (ServerPlayer player : serverLevel.players()) {
            if (!player.isAlive()) continue;
            double distSq = player.distanceToSqr(self);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                target = player;
            }
        }

        if (target != null) {
            self.getPhaseManager().setPhase(EnderDragonPhase.STRAFE_PLAYER);
            DragonStrafePlayerPhase strafe = self.getPhaseManager().getPhase(EnderDragonPhase.STRAFE_PLAYER);
            strafe.setTarget(target);
        } else {
            self.getPhaseManager().setPhase(EnderDragonPhase.LANDING_APPROACH);
        }
    }
}
