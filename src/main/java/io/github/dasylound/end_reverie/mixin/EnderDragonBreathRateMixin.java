package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonPhaseCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonHoldingPatternPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonLandingApproachPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonTakeoffPhase;
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 末影龙 p2 的阶段吐息（龙息火球）：
 * 原版只在 STRAFE_PLAYER 阶段、有视线且朝向对准的窄窗口内发射一次，随后切走阶段。
 * 本 Mixin 让 p2（血量 &lt;= 半血）时的飞行巡游阶段（盘旋 / 扫射 / 起飞 / 接近降落）每 30 tick（1.5 秒）
 * 额外朝 64 格内最近的非创造/旁观玩家发射一颗 DragonFireball，从龙头位置出射，不干扰原版阶段切换与其余行为。
 * p1 阶段不生效（恢复原版）。
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonBreathRateMixin {

    private static final int BREATH_INTERVAL_TICKS = 30;

    @Unique
    private int endReverie$breathCounter;

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void endReverie$frequentDragonBreath(CallbackInfo ci) {
        EnderDragon self = (EnderDragon) (Object) this;
        Level level = self.level();
        if (level.isClientSide() || self.isDeadOrDying()) return;

        // p1（血量高于半血）不额外发射龙息火球，保持原版；p2 才使用额外的飞行吐息
        if (!DragonPhaseCombat.isSecondPhase(self)) return;

        DragonPhaseInstance phase = self.getPhaseManager().getCurrentPhase();
        if (!(phase instanceof DragonHoldingPatternPhase)
            && !(phase instanceof DragonStrafePlayerPhase)
            && !(phase instanceof DragonTakeoffPhase)
            && !(phase instanceof DragonLandingApproachPhase)) return;

        if (!(level instanceof ServerLevel serverLevel)) return;

        ServerPlayer target = null;
        double bestDistSq = 64.0D * 64.0D;
        for (ServerPlayer player : serverLevel.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            double distSq = player.distanceToSqr(self);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                target = player;
            }
        }
        if (target == null) return;

        if (++this.endReverie$breathCounter < BREATH_INTERVAL_TICKS) return;
        this.endReverie$breathCounter = 0;

        EnderDragonPart head = self.head;
        Vec3 origin = new Vec3(head.getX(), head.getY(0.5D), head.getZ());
        Vec3 direction = target.getEyePosition().subtract(origin).normalize();
        DragonFireball fireball = new DragonFireball(level, self, direction);
        fireball.snapTo(origin.x, origin.y, origin.z, 0.0F, 0.0F);
        level.addFreshEntity(fireball);
        if (!self.isSilent()) {
            serverLevel.levelEvent(null, 1017, self.blockPosition(), 0);
        }
    }
}
