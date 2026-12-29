package io.github.dasylound.end_reverie;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * 沉重套装机制：
 * - 穿戴任意沉重件：移速 ×0.75、受到伤害减免 50%、被近战武器攻击时对手武器额外损耗 2 点耐久。
 * - 穿齐四件：立即获得 10 点黄血（吸收护盾），每 2 秒回复 1 点，上限 10；
 *   脱下套装时清空护盾并撤销移速惩罚。
 */
public final class HeavyArmorEvents {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** 移速 -25%：ADD_MULTIPLIED_TOTAL 让最终移速 ×0.75，且不随穿戴件数重复叠加 */
    private static final AttributeModifier SLOWNESS = new AttributeModifier(
        EndReverie.id("heavy_armor.slowness"), -0.25D,
        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private static final float MAX_ABSORPTION = 10.0F;
    /** 1.21.11 的 setAbsorptionAmount 会被 MAX_ABSORPTION 属性（默认 0）夹断，穿齐整套时必须先解锁上限 */
    private static final AttributeModifier ABSORPTION_CAP = new AttributeModifier(
        EndReverie.id("heavy_armor.absorption_cap"), MAX_ABSORPTION,
        AttributeModifier.Operation.ADD_VALUE);
    private static final float ABSORPTION_PER_REGEN = 1.0F;
    private static final int REGEN_INTERVAL_TICKS = 40;
    private static final int WEAPON_EXTRA_DAMAGE = 2;

    private static final Map<Player, Boolean> HAD_ANY = new WeakHashMap<>();
    private static final Map<Player, Boolean> HAD_FULL = new WeakHashMap<>();
    private static final Map<Player, Integer> REGEN_TIMERS = new WeakHashMap<>();

    private HeavyArmorEvents() {}

    /** 是否为沉重套装部件 */
    public static boolean isHeavyArmor(ItemStack stack) {
        return stack.is(EndReverie.HEAVY_HELMET.get())
            || stack.is(EndReverie.HEAVY_CHESTPLATE.get())
            || stack.is(EndReverie.HEAVY_LEGGINGS.get())
            || stack.is(EndReverie.HEAVY_BOOTS.get());
    }

    /** 玩家身上穿戴的沉重套装件数（0~4） */
    public static int countPieces(Player player) {
        int count = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (isHeavyArmor(player.getItemBySlot(slot))) {
                count++;
            }
        }
        return count;
    }

    /** 同步移速惩罚：只在穿戴状态切换时增删修改器，避免每 tick 写属性 */
    private static void applySlowness(Player player, boolean active) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean present = speed.hasModifier(SLOWNESS.id());
        if (active && !present) {
            speed.addPermanentModifier(SLOWNESS);
        } else if (!active && present) {
            speed.removeModifier(SLOWNESS.id());
        }
    }

    /** 同步吸收护盾上限：穿齐整套 +10，脱下撤销 */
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

    /** 每 tick 维护移速惩罚与整套 10 点黄血 / 每 2 秒回 1 点 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level().isClientSide()) return;

        int pieces = countPieces(player);
        boolean any = pieces > 0;
        boolean full = pieces == ARMOR_SLOTS.length;

        if (any != Boolean.TRUE.equals(HAD_ANY.put(player, any))) {
            applySlowness(player, any);
        }

        if (full) {
            applyAbsorptionCap(player, true);
            if (!Boolean.TRUE.equals(HAD_FULL.put(player, true))) {
                // 刚穿齐整套：立刻补满 10 点黄血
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

    /**
     * 沉重套装受伤逻辑：伤害减半；若是近战武器直接命中，对手主手武器额外掉 2 点耐久。
     * 弹射物、环境伤害不扣攻击者武器耐久。
     */
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        if (countPieces(player) == 0) return;

        event.setAmount(event.getAmount() * 0.5F);

        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        if (!(attacker instanceof LivingEntity living) || attacker == player) return;
        if (source.getDirectEntity() != attacker || source.is(DamageTypeTags.IS_PROJECTILE)) return;

        ItemStack weapon = living.getMainHandItem();
        if (weapon.getMaxDamage() > 0) {
            weapon.hurtAndBreak(WEAPON_EXTRA_DAMAGE, living, EquipmentSlot.MAINHAND);
        }
    }
}
