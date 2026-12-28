package io.github.dasylound.end_reverie;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 亡灵属性抗性体系：
 * 1 点抗性减免来自亡灵属性来源的 20% 伤害（线性叠加，最高 5 点 = 100% 减免）。
 * 原版亡灵标签 #minecraft:undead 与本模组新亡灵（吸血鬼、石像鬼、喋血蝙蝠）
 * 统一纳入 #end_reverie:undead_resistance_sources，并保留实体类型兜底判定。
 * 百灵合金套每件提供 0.5 点抗性，四件齐全共 2 点 = 40% 减免。
 */
public final class UndeadResistance {
    public static final DeferredRegister<Attribute> ATTRIBUTES =
        DeferredRegister.create(Registries.ATTRIBUTE, EndReverie.MODID);

    public static final RegistryObject<Attribute> UNDEAD_RESISTANCE = ATTRIBUTES.register(
        "undead_resistance",
        () -> new Attribute("attribute.name.end_reverie.undead_resistance", 0.0) {}
            .setSyncable(true)
            .setSentiment(Attribute.Sentiment.POSITIVE)
    );

    public static final TagKey<EntityType<?>> UNDEAD_SOURCES = TagKey.create(
        Registries.ENTITY_TYPE, EndReverie.id("undead_resistance_sources"));

    /** 每 1 点抗性减免的伤害比例。 */
    public static final double REDUCTION_PER_POINT = 0.20;
    /** 百灵合金套每个部位提供的抗性点数。 */
    public static final double PER_ARMOR_PIECE = 0.5;

    private UndeadResistance() {}

    /** 构建百灵合金套单件属性：护甲/韧性/击退抗性 + 0.5 点亡灵属性抗性。 */
    public static ItemAttributeModifiers armorAttributes(
        ArmorType type, double armor, double toughness, double knockbackResistance
    ) {
        String name = type.getName();
        EquipmentSlotGroup slot = EquipmentSlotGroup.bySlot(type.getSlot());
        return ItemAttributeModifiers.builder()
            .add(Attributes.ARMOR,
                new AttributeModifier(EndReverie.id("bailing.armor." + name), armor,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(EndReverie.id("bailing.toughness." + name), toughness,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(Attributes.KNOCKBACK_RESISTANCE,
                new AttributeModifier(EndReverie.id("bailing.knockback." + name), knockbackResistance,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(UNDEAD_RESISTANCE.getHolder().orElseThrow(),
                new AttributeModifier(EndReverie.id("bailing.undead_resistance." + name), PER_ARMOR_PIECE,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .build();
    }

    /** 是否属于亡灵属性来源（原版亡灵 + 本模组吸血鬼/石像鬼/喋血蝙蝠）。 */
    public static boolean isUndeadSource(Entity entity) {
        if (entity == null) return false;
        if (entity.getType().is(UNDEAD_SOURCES)) return true;
        return entity instanceof LowerVampireEntity
            || entity instanceof AdvancedVampireEntity
            || entity instanceof BloodthirstyBatEntity
            || entity instanceof GargoyleEntity;
    }

    /** 亡灵属性伤害按抗性点数线性减免：1 点 20%，2 点 40%，以此类推。 */
    public static void onLivingHurt(LivingHurtEvent event) {
        DamageSource source = event.getSource();
        if (!isUndeadSource(source.getEntity()) && !isUndeadSource(source.getDirectEntity())) return;

        var instance = event.getEntity().getAttribute(UNDEAD_RESISTANCE.getHolder().orElseThrow());
        if (instance == null) return;
        double resistance = instance.getValue();
        if (resistance <= 0.0) return;

        double factor = Math.max(0.0, 1.0 - resistance * REDUCTION_PER_POINT);
        if (factor < 1.0) {
            event.setAmount((float) (event.getAmount() * factor));
        }
    }
}
