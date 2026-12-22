package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;

/**
 * 吸血鬼系生物的「银克制档位」。
 * 下级吸血鬼吃全额银克制；高级吸血鬼与喋血蝙蝠吃削弱版克制。
 * 所有银克制数值集中在 {@link VampireEvents} / {@link SilverAwareTargetGoal} / {@link VampireAttackGoal}
 * 通过 {@link #of(LivingEntity)} 分流，避免写死在单一实体类型上。
 */
public enum VampireTier {
    /** 下级吸血鬼：加伤 ×1.5 / 抑制吸血 30 秒 / 吸收 8 点 / 追踪 45→10 / 攻速减半 / 荆棘 30% */
    LOWER(1.5F, 600, 8.0F, 10.0D, 2.0D, 0.30F, 3.0F),
    /** 高级吸血鬼 + 喋血蝙蝠：加伤 ×1.25 / 抑制吸血 15 秒 / 吸收 4 点 / 追踪 45→25 / 冷却×1.5 / 荆棘 15% */
    ADVANCED(1.25F, 300, 4.0F, 25.0D, 1.5D, 0.15F, 3.0F);

    /** 银工具/银特质对吸血鬼的最终伤害倍率 */
    public final float silverDamageMultiplier;
    /** 银剑/银特质施加「抑制吸血」持续 tick */
    public final int suppressLifestealTicks;
    /** 银甲保护目标被吸血鬼攻击时获得的吸收点数（持续 4 tick） */
    public final float absorptionAmount;
    /** 银甲保护目标的追踪半径（格） */
    public final double silverFollowRange;
    /** 银甲保护目标时攻击冷却倍率（1.0=常规，>1 变慢） */
    public final double attackCooldownFactor;
    /** 吸血鬼攻击银甲保护目标触发荆棘反伤的概率 */
    public final float thornsChance;
    /** 荆棘反伤伤害点数 */
    public final float thornsDamage;

    VampireTier(float silverDamageMultiplier, int suppressLifestealTicks, float absorptionAmount,
                double silverFollowRange, double attackCooldownFactor, float thornsChance, float thornsDamage) {
        this.silverDamageMultiplier = silverDamageMultiplier;
        this.suppressLifestealTicks = suppressLifestealTicks;
        this.absorptionAmount = absorptionAmount;
        this.silverFollowRange = silverFollowRange;
        this.attackCooldownFactor = attackCooldownFactor;
        this.thornsChance = thornsChance;
        this.thornsDamage = thornsDamage;
    }

    /** 判断吸血鬼系实体所属档位；非吸血鬼返回 null。 */
    public static VampireTier of(LivingEntity entity) {
        if (entity instanceof LowerVampireEntity) return LOWER;
        if (entity instanceof AdvancedVampireEntity || entity instanceof BloodthirstyBatEntity) return ADVANCED;
        return null;
    }
}
