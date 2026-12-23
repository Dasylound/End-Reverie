package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.phys.AABB;

/**
 * 银甲感知目标：受银保护（整套银甲 / 整套银特质盔甲）的目标对吸血鬼的「追踪范围」会被削减。
 * 削减半径按 {@link VampireTier} 分流：下级吸血鬼 45→10，高级吸血鬼与喋血蝙蝠 45→25。
 * - 发现阶段：selector 过滤掉削减半径外的银保护目标（无银保护的目标仍按 FOLLOW_RANGE=45 发现）。
 * - 追踪阶段：目标已锁定后若受银保护且跑出削减半径，主动放弃，不再追击。
 */
public class SilverAwareTargetGoal<T extends LivingEntity> extends NearestAttackableTargetGoal<T> {

    private final Mob mob;
    private final double silverFollowRange;
    private final double silverFollowRangeSq;

    public SilverAwareTargetGoal(Mob mob, Class<T> targetClass, boolean mustSee) {
        this(mob, targetClass, mustSee, false);
    }

    /** werewolfPriority=true 时：追踪范围内出现狼人，则放弃其他目标，让狼人成为最高仇恨 */
    public SilverAwareTargetGoal(Mob mob, Class<T> targetClass, boolean mustSee, boolean werewolfPriority) {
        super(mob, targetClass, mustSee, silverRangeSelector(mob, werewolfPriority));
        this.mob = mob;
        VampireTier tier = VampireTier.of(mob);
        this.silverFollowRange = tier == null ? 10.0D : tier.silverFollowRange;
        this.silverFollowRangeSq = this.silverFollowRange * this.silverFollowRange;
    }

    /** 构造一个绑定到指定 mob 的 selector（静态工厂，避免 super() 前引用 this） */
    private static TargetingConditions.Selector silverRangeSelector(Mob mob, boolean werewolfPriority) {
        VampireTier tier = VampireTier.of(mob);
        double rangeSq = Math.pow(tier == null ? 10.0D : tier.silverFollowRange, 2);
        return (LivingEntity candidate, ServerLevel level) -> {
            if (VampireAllegiance.isBoundPlayer(mob, candidate)) {
                return false;
            }
            if (werewolfPriority && hasNearbyWerewolf(mob, level)) {
                return false;
            }
            if (SilverArmorUtil.isSilverProtected(candidate)) {
                return candidate.distanceToSqr(mob) <= rangeSq;
            }
            return true;
        };
    }

    /** 追踪范围内是否存在狼人（狼人对吸血鬼拥有最高仇恨优先级） */
    public static boolean hasNearbyWerewolf(Mob mob, ServerLevel level) {
        double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
        AABB box = new AABB(mob.getX() - range, mob.getY() - range, mob.getZ() - range,
            mob.getX() + range, mob.getY() + range, mob.getZ() + range);
        return !level.getEntitiesOfClass(WerewolfEntity.class, box).isEmpty();
    }

    /** 目标已锁定后：若穿银甲且跑出削减半径则放弃追踪 */
    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        if (target != null && VampireAllegiance.isBoundPlayer(this.mob, target)) {
            return false;
        }
        if (target != null && SilverArmorUtil.isSilverProtected(target)
            && this.mob.distanceToSqr(target) > this.silverFollowRangeSq) {
            return false;
        }
        return super.canContinueToUse();
    }
}
