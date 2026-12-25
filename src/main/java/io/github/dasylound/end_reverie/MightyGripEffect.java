package io.github.dasylound.end_reverie;

import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 怪力：喝下怪力药水后获得的永久增益，攻击伤害 +2（空手 1 → 3，武器同样 +2）。
 * 药水本身带无限时长；MightyGripPermanent 再把状态写入玩家持久化 NBT，
 * 确保死亡、重进世界、/effect clear 后仍会自动恢复。
 */
public class MightyGripEffect extends MobEffect {
    public static final double ATTACK_BONUS = 2.0D;

    public MightyGripEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xE87634);
        this.addAttributeModifier(Attributes.ATTACK_DAMAGE,
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "mighty_grip_attack"),
            ATTACK_BONUS, AttributeModifier.Operation.ADD_VALUE);
    }
}
