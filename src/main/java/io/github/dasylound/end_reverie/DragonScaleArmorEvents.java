package io.github.dasylound.end_reverie;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.Holder;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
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
 * 龙鳞合金套机制（龙息合金装的下一阶）：
 * <p>继承龙息套血脉：任一件提供抗火，每件延续 0.5 点亡灵属性抗性；
 * 每件 5% 固定免伤（四件 20%），穿齐四件获得 6 点黄血，扣盾后每 2 秒回 1 点。
 * <p>部位特效：头盔夜视、胸甲约等于荆棘 II 的反伤、护腿约等于迅捷 I 的加速、
 * 靴子约等于摔落保护 IV 的缓冲（原版摔落保护 IV = 免伤 12 点）。
 */
public final class DragonScaleArmorEvents {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** 每件 5% 固定免伤：与护甲值/附魔无关的乘算减免，四件合计 20%。 */
    public static final float FIXED_REDUCTION_PER_PIECE = 0.05F;
    public static final float MAX_ABSORPTION = 6.0F;
    public static final float FALL_DAMAGE_PROTECTION = 12.0F; // 原版摔落保护 IV
    public static final float THORNS_CHANCE = 0.30F;          // 原版荆棘 II
    public static final float THORNS_MIN_DAMAGE = 1.0F;
    public static final float THORNS_MAX_DAMAGE = 5.0F;

    private static final float ABSORPTION_PER_REGEN = 1.0F;
    private static final int REGEN_INTERVAL_TICKS = 40; // 2 秒
    /** 头盔夜视一次给足 15 秒，仅在剩余不足 3 秒时续期，杜绝每 tick 覆盖造成画面闪烁。 */
    private static final int ARMOR_EFFECT_DURATION = 300;
    private static final int EFFECT_REFRESH_THRESHOLD = 60;

    private static final AttributeModifier ABSORPTION_CAP = new AttributeModifier(
        EndReverie.id("dragon_scale_armor.absorption_cap"), MAX_ABSORPTION,
        AttributeModifier.Operation.ADD_VALUE);

    private static final Map<Player, Boolean> HAD_FULL = new WeakHashMap<>();
    private static final Map<Player, Integer> REGEN_TIMERS = new WeakHashMap<>();

    private DragonScaleArmorEvents() {}

    /** 单件属性：护甲（较龙息 +1）/韧性/击退抗性 + 百灵血脉的 0.5 点亡灵属性抗性。 */
    public static ItemAttributeModifiers armorAttributes(ArmorType type, double armor) {
        String name = type.getName();
        EquipmentSlotGroup slot = EquipmentSlotGroup.bySlot(type.getSlot());
        return ItemAttributeModifiers.builder()
            .add(Attributes.ARMOR,
                new AttributeModifier(EndReverie.id("dragon_scale.armor." + name), armor,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(EndReverie.id("dragon_scale.toughness." + name), 6.0,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(Attributes.KNOCKBACK_RESISTANCE,
                new AttributeModifier(EndReverie.id("dragon_scale.knockback." + name), 0.2,
                    AttributeModifier.Operation.ADD_VALUE), slot)
            .add(UndeadResistance.UNDEAD_RESISTANCE.getHolder().orElseThrow(),
                new AttributeModifier(EndReverie.id("dragon_scale.undead_resistance." + name),
                    UndeadResistance.PER_ARMOR_PIECE, AttributeModifier.Operation.ADD_VALUE), slot)
            .build();
    }

    public static boolean isDragonScaleArmor(ItemStack stack) {
        return stack.is(EndReverie.DRAGON_SCALE_HELMET.get())
            || stack.is(EndReverie.DRAGON_SCALE_CHESTPLATE.get())
            || stack.is(EndReverie.DRAGON_SCALE_LEGGINGS.get())
            || stack.is(EndReverie.DRAGON_SCALE_BOOTS.get());
    }

    public static int countPieces(Player player) {
        int count = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (isDragonScaleArmor(player.getItemBySlot(slot))) count++;
        }
        return count;
    }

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

    /** 装备效果续期：仅在缺失或剩余不足 3 秒时补到 15 秒，避免每 tick 重发同步包让客户端画面闪烁。 */
    private static void refreshArmorEffect(Player player, Holder<MobEffect> effect) {
        MobEffectInstance current = player.getEffect(effect);
        if (current != null && current.getDuration() > EFFECT_REFRESH_THRESHOLD) return;
        player.addEffect(new MobEffectInstance(effect, ARMOR_EFFECT_DURATION, 0, true, false));
    }

    /** 每 tick 维护抗火灭火、夜视/迅捷、整套 6 点黄血与每 2 秒回 1 点。 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level().isClientSide()) return;

        int pieces = countPieces(player);
        if (pieces > 0 && player.getRemainingFireTicks() > 0) {
            player.setRemainingFireTicks(0);
        }

        // 头盔：夜视 15 秒并平稳续期（无粒子、隐藏效果条）；护腿：迅捷 I（+20% 移速）
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(EndReverie.DRAGON_SCALE_HELMET.get())) {
            refreshArmorEffect(player, MobEffects.NIGHT_VISION);
        }
        if (player.getItemBySlot(EquipmentSlot.LEGS).is(EndReverie.DRAGON_SCALE_LEGGINGS.get())) {
            refreshArmorEffect(player, MobEffects.SPEED);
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

    /** 返回 true 表示取消该次伤害：抗火、摔落保护 IV、每件 5% 固定免伤。 */
    public static boolean onLivingHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return false;
        if (player.level().isClientSide()) return false;
        int pieces = countPieces(player);
        if (pieces == 0) return false;

        if (event.getSource().is(DamageTypeTags.IS_FIRE)) {
            player.setRemainingFireTicks(0);
            return true;
        }
        if (player.getItemBySlot(EquipmentSlot.FEET).is(EndReverie.DRAGON_SCALE_BOOTS.get())
            && event.getSource().is(DamageTypeTags.IS_FALL)
            && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setAmount(Math.max(0.0F, event.getAmount() - FALL_DAMAGE_PROTECTION));
            if (event.getAmount() <= 0.0F) return true;
        }
        event.setAmount(event.getAmount() * (1.0F - FIXED_REDUCTION_PER_PIECE * pieces));
        return false;
    }

    /** 胸甲：约等于荆棘 II 的反伤（30% 触发，1~5 点 thorns 伤害）。 */
    public static void onThornsAttack(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        if (event.getAmount() <= 0.0F) return;
        if (!player.getItemBySlot(EquipmentSlot.CHEST).is(EndReverie.DRAGON_SCALE_CHESTPLATE.get())) return;

        LivingEntity attacker = event.getSource().getEntity() instanceof LivingEntity living
            ? living : null;
        if (attacker == null || attacker == player || !attacker.isAlive()) return;
        if (player.getRandom().nextFloat() >= THORNS_CHANCE) return;

        float dmg = THORNS_MIN_DAMAGE
            + player.getRandom().nextFloat() * (THORNS_MAX_DAMAGE - THORNS_MIN_DAMAGE);
        attacker.hurt(player.level().damageSources().thorns(player), dmg);
    }
}
