package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 脆化：负面效果。每级使持有者受到的伤害增加 2 点（额外伤害，计算在护甲之后）。
 * 这部分额外伤害会被「抗性提升」按原版比例（每级 20%）减免，结算逻辑见 {@link DragonPhaseCombat#onLivingDamage}。
 *
 * <p>目前由末影龙 p1 阶段的「龙威」随机施加（1 级，5 秒）。
 */
public class BrittleEffect extends MobEffect {

    /** 效果图标底色（暗紫） */
    public static final int COLOR = 0x8A4FD0;
    /** 每级额外受到的伤害 */
    public static final float DAMAGE_PER_LEVEL = 2.0F;

    public BrittleEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }
}
