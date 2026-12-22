package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

/**
 * 下级吸血鬼专用近战攻击目标：左右手交替挥击。
 * 原版 {@link MeleeAttackGoal} 固定用主手攻击，这里覆写攻击执行，
 * 每次攻击后切换 InteractionHand，使抬手动画在左右手之间轮换。
 *
 * 抬手动画由原版 swing(hand) 触发：进入攻击距离并冷却结束时抬手，
 * 伤害在挥手中结算，随后 attackAnim 自然回落把手放下。
 * 平时不保持抬手姿态（渲染器 getArmPose 恒为 EMPTY）。
 */
public class VampireAttackGoal extends MeleeAttackGoal {
    /** 下一击要使用的手，攻击后取反实现交替 */
    private InteractionHand nextHand = InteractionHand.MAIN_HAND;
    /** 本次攻击冷却是否按「目标穿银甲」翻倍（仅在 resetAttackCooldown 期间为 true） */
    private boolean silverCooldown = false;

    public VampireAttackGoal(PathfinderMob mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
        super(mob, speedModifier, followingTargetEvenIfNotSeen);
    }

    /**
     * 目标穿齐银甲时攻击冷却按档位变慢（下级 ×2，高级/蝙蝠 ×1.5）。
     * 只在 silverCooldown 标志置位期间生效，避免影响寻路重算等其他 tick 调整。
     */
    @Override
    protected int adjustedTickDelay(int ticks) {
        if (!silverCooldown) return super.adjustedTickDelay(ticks);
        VampireTier tier = VampireTier.of(this.mob);
        double factor = tier == null ? 2.0D : tier.attackCooldownFactor;
        return Math.max(1, (int) Math.round(super.adjustedTickDelay(ticks) * factor));
    }

    /**
     * 复制原版攻击判定，但用 nextHand 挥击并在每次攻击后切换到另一只手。
     * 原版实现（1.21.11）：
     *   if (canPerformAttack(target)) {
     *       resetAttackCooldown();
     *       mob.swing(InteractionHand.MAIN_HAND);
     *       mob.doHurtTarget(getServerLevel(mob), target);
     *   }
     */
    @Override
    protected void checkAndPerformAttack(LivingEntity target) {
        if (this.canPerformAttack(target)) {
            // 目标受银保护 → 本次攻击冷却翻倍（攻速减半）
            this.silverCooldown = SilverArmorUtil.isSilverProtected(target);
            this.resetAttackCooldown();
            this.silverCooldown = false;
            this.mob.swing(this.nextHand);
            this.mob.doHurtTarget((ServerLevel) this.mob.level(), target);
            // 交替：主手 <-> 副手
            this.nextHand = (this.nextHand == InteractionHand.MAIN_HAND)
                ? InteractionHand.OFF_HAND
                : InteractionHand.MAIN_HAND;
        }
    }
}
