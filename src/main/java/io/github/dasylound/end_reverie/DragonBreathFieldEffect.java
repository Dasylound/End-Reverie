package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 龙息侵蚀：站在孪生恐惧召唤的龙息范围内时获得，
 * 移速 -50%、护甲值与护甲韧性 -20%（另由 TwinTerrorEvents 削弱 20% 免伤）。
 */
public class DragonBreathFieldEffect extends MobEffect {

    public DragonBreathFieldEffect() {
        super(MobEffectCategory.HARMFUL, 0x8E1B33,
            PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F));
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED,
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "dragon_breath_field_speed"),
            -0.5D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        this.addAttributeModifier(Attributes.ARMOR,
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "dragon_breath_field_armor"),
            -0.2D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        this.addAttributeModifier(Attributes.ARMOR_TOUGHNESS,
            Identifier.fromNamespaceAndPath(EndReverie.MODID, "dragon_breath_field_toughness"),
            -0.2D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
