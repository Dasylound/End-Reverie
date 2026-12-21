package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

/**
 * 银甲感知目标：受银保护（整套银甲 / 整套银特质盔甲）的目标对吸血鬼的「追踪范围」从 45 削减到 10。
 * - 发现阶段：selector 过滤掉 10 格外的银保护目标（无银保护的目标仍按原版 FOLLOW_RANGE=45 发现）。
 * - 追踪阶段：目标已锁定后若受银保护且跑出 10 格，主动放弃，不再追击。
 */
public class SilverAwareTargetGoal<T extends LivingEntity> extends NearestAttackableTargetGoal<T> {

    /** 穿银甲目标的追踪半径（格） */
    private static final double SILVER_FOLLOW_RANGE = 10.0D;
    private static final double SILVER_FOLLOW_RANGE_SQ = SILVER_FOLLOW_RANGE * SILVER_FOLLOW_RANGE;

    private final Mob mob;

    public SilverAwareTargetGoal(Mob mob, Class<T> targetClass, boolean mustSee) {
        super(mob, targetClass, mustSee, silverRangeSelector(mob));
        this.mob = mob;
    }

    /** 构造一个绑定到指定 mob 的 selector（静态工厂，避免 super() 前引用 this） */
    private static TargetingConditions.Selector silverRangeSelector(Mob mob) {
        return (LivingEntity candidate, ServerLevel level) -> {
            if (SilverArmorUtil.isSilverProtected(candidate)) {
                return candidate.distanceToSqr(mob) <= SILVER_FOLLOW_RANGE_SQ;
            }
            return true;
        };
    }

    /** 目标已锁定后：若穿银甲且跑出 10 格则放弃追踪 */
    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        if (target != null && SilverArmorUtil.isSilverProtected(target)
            && this.mob.distanceToSqr(target) > SILVER_FOLLOW_RANGE_SQ) {
            return false;
        }
        return super.canContinueToUse();
    }
}
