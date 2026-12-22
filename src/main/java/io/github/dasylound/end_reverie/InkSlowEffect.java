package io.github.dasylound.end_reverie;

import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 墨缚：墨均命中时施加 5 秒，移动、攻击、方块破坏速度统一降 50%。
 */
public class InkSlowEffect extends MobEffect {
    public InkSlowEffect() {
        super(MobEffectCategory.HARMFUL, 0x1A1A22);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED,
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "ink_slow_movement"),
            -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        this.addAttributeModifier(Attributes.ATTACK_SPEED,
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "ink_slow_attack_speed"),
            -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        this.addAttributeModifier(Attributes.BLOCK_BREAK_SPEED,
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "ink_slow_mining"),
            -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
