package io.github.dasylound.end_reverie.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonHoldingPatternPhase;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 末影龙盘旋每走完一圈的降落判定改为「没降落就把概率翻倍」：
 * 原版每圈以 1 / (存活水晶数 + 3) 的概率切入降落接近阶段；本 Mixin 在此基础上每多空一圈概率 ×2，
 * 直到 100% 必降。祭坛水晶全存活时仍由 {@link EnderDragonPatrolDurationMixin} 锁盘旋，不参与翻倍。
 */
@Mixin(DragonHoldingPatternPhase.class)
public abstract class DragonHoldingPatternLandingChanceMixin {

    @Shadow
    @Final
    protected EnderDragon dragon;

    @Unique
    private int endReverie$missedLandingRolls;

    @Redirect(
        method = "findNewTarget",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt(I)I", ordinal = 0)
    )
    private int endReverie$doublingLandingRoll(RandomSource random, int bound) {
        if (dragon.level() instanceof ServerLevel serverLevel && dragon.getDragonFight() != null) {
            int total = SpikeFeature.getSpikesForLevel(serverLevel).size();
            if (total > 0 && dragon.getDragonFight().getCrystalsAlive() >= total) {
                this.endReverie$missedLandingRolls = 0;
                return 1;
            }
        }
        double chance = Math.min(1.0D,
            (1.0D / bound) * Math.pow(2.0D, Math.min(this.endReverie$missedLandingRolls, 20)));
        if (random.nextDouble() < chance) {
            this.endReverie$missedLandingRolls = 0;
            return 0;
        }
        this.endReverie$missedLandingRolls++;
        return 1;
    }
}
