package io.github.dasylound.end_reverie;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * 龙息合金套机制：
 * <p>每个部位：抗火（免疫火焰/岩浆及灼烧，不熄灭自身火焰即持续灭火）、额外 2.5% 固定免伤，
 * 并延续百灵合金套每件 0.5 点亡灵属性抗性的血脉特点。
 * <p>四件齐全：固定免伤合计 10%，立刻获得 4 点黄血（吸收护盾），扣盾后每 2 秒回复 1 点，
 * 上限 4；脱下整套时清空龙息护盾并撤销吸收上限。
 */
public final class DragonBreathArmorEvents {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** 每件 2.5% 固定免伤：与护甲值/附魔无关的乘算减免，四件合计 10%。 */
    public static final float FIXED_REDUCTION_PER_PIECE = 0.025F;
    public static final float MAX_ABSORPTION = 4.0F;
    private static final float ABSORPTION_PER_REGEN = 1.0F;
    private static final int REGEN_INTERVAL_TICKS = 40; // 2 秒

    /** 1.21.11 的 MAX_ABSORPTION 默认为 0，穿齐整套时必须先解锁上限。 */
    private static final AttributeModifier ABSORPTION_CAP = new AttributeModifier(
        EndReverie.id("dragon_breath_armor.absorption_cap"), MAX_ABSORPTION,
        AttributeModifier.Operation.ADD_VALUE);

    private static final Map<Player, Boolean> HAD_FULL = new WeakHashMap<>();
    private static final Map<Player, Integer> REGEN_TIMERS = new WeakHashMap<>();

    private DragonBreathArmorEvents() {}

    /** 单件属性：护甲/韧性/击退抗性 + 百灵血脉的 0.5 点亡灵属性抗性。 */
    public static ItemAttributeModifiers armorAttributes(ArmorType type, double armor) {
        String name = type.getName();
        EquipmentSlotGroup slot = EquipmentSlotGroup.bySlot(type.getSlot());
        return ItemAttributeModifiers.builder()
            .add(Attributes.ARMOR,
                new AttributeModifier(EndReverie.id("dragon_breath.armor." + name), armor,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(EndReverie.id("dragon_breath.toughness." + name), 6.0,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(Attributes.KNOCKBACK_RESISTANCE,
                new AttributeModifier(EndReverie.id("dragon_breath.knockback." + name), 0.2,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(UndeadResistance.UNDEAD_RESISTANCE.getHolder().orElseThrow(),
                new AttributeModifier(EndReverie.id("dragon_breath.undead_resistance." + name),
                    UndeadResistance.PER_ARMOR_PIECE, AttributeModifier.Operation.ADD_VALUE), slot)
            .build();
    }

    public static boolean isDragonBreathArmor(ItemStack stack) {
        return stack.is(EndReverie.DRAGON_BREATH_HELMET.get())
            || stack.is(EndReverie.DRAGON_BREATH_CHESTPLATE.get())
            || stack.is(EndReverie.DRAGON_BREATH_LEGGINGS.get())
            || stack.is(EndReverie.DRAGON_BREATH_BOOTS.get());
    }

    /** 玩家身上穿戴的龙息合金装件数（0~4）。 */
    public static int countPieces(Player player) {
        int count = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (isDragonBreathArmor(player.getItemBySlot(slot))) count++;
        }
        return count;
    }

    /** 同步吸收护盾上限：穿齐整套 +4，脱下撤销。 */
    private static void applyAbsorptionCap(Player player, boolean active) {
        AttributeInstance max = player.getAttribute(Attributes.MAX_ABSORPTION);
        if (max == null) return;
        boolean present = max.hasModifier(ABSORPTION_CAP.id());
        if (active && !present) {
            max.addPermanentModifier(ABSORPTION_CAP);
        } else if (!active && present) {
            max.removeModifier(ABSORPTION_CAP.id());
        }
    }

    /** 每 tick 维护抗火灭火与整套 4 点黄血 / 每 2 秒回 1 点。 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level().isClientSide()) return;

        int pieces = countPieces(player);
        if (pieces > 0 && player.getRemainingFireTicks() > 0) {
            player.setRemainingFireTicks(0);
        }
        boolean full = pieces == ARMOR_SLOTS.length;

        if (full) {
            applyAbsorptionCap(player, true);
            if (!Boolean.TRUE.equals(HAD_FULL.put(player, true))) {
                player.setAbsorptionAmount(MAX_ABSORPTION);
                REGEN_TIMERS.put(player, 0);
                return;
            }
            int timer = REGEN_TIMERS.getOrDefault(player, 0) + 1;
            if (timer >= REGEN_INTERVAL_TICKS) {
                timer = 0;
                if (player.getAbsorptionAmount() < MAX_ABSORPTION) {
                    player.setAbsorptionAmount(Math.min(MAX_ABSORPTION,
                        player.getAbsorptionAmount() + ABSORPTION_PER_REGEN));
                }
            }
            REGEN_TIMERS.put(player, timer);
        } else if (Boolean.TRUE.equals(HAD_FULL.put(player, false))) {
            applyAbsorptionCap(player, false);
            player.setAbsorptionAmount(0.0F);
            REGEN_TIMERS.remove(player);
        }
    }

    /** 返回 true 表示取消该次伤害：任一龙息件提供抗火，其余伤害按件数固定减伤 2.5% × 件数。 */
    public static boolean onLivingHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return false;
        if (player.level().isClientSide()) return false;
        int pieces = countPieces(player);
        if (pieces == 0) return false;

        if (event.getSource().is(DamageTypeTags.IS_FIRE)) {
            player.setRemainingFireTicks(0);
            return true;
        }
        event.setAmount(event.getAmount() * (1.0F - FIXED_REDUCTION_PER_PIECE * pieces));
        return false;
    }
}
