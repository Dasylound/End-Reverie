package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * 吸血鬼系（下级 / 高级 / 喋血蝙蝠）相关的伤害事件处理。
 * 银克制数值按 {@link VampireTier} 分流：下级吃全额克制，高级与喋血蝙蝠吃削弱版克制。
 * 1. 银系工具 / 带银特质的原版工具对吸血鬼造成最终伤害 ×倍率（下级 1.5 / 高级 1.25）
 * 2. 玩家受银保护被吸血鬼攻击时，获得伤害吸收（下级 8 点 / 高级 4 点，持续 0.2 秒）
 * 3. 银剑 / 带银特质的原版工具命中吸血鬼后施加「抑制吸血」（下级 30 秒 / 高级 15 秒）
 * 4. 吸血鬼攻击受银保护的生物时，按概率触发荆棘反伤（下级 30% / 高级 15%，3 点）
 *
 * 吸血回血本身在各自实体 {@code doHurtTarget} 中实现。
 */
public final class VampireEvents {

    // 银系工具集合（武器 + 采集工具，共 6 件）
    private static final RegistryObject<Item>[] SILVER_TOOLS = new RegistryObject[]{
        EndReverie.SILVER_SWORD, EndReverie.SILVER_AXE, EndReverie.SILVER_PICKAXE,
        EndReverie.SILVER_SHOVEL, EndReverie.SILVER_HOE, EndReverie.SILVER_SPEAR
    };

    /** 伤害吸收效果持续 0.2 秒 = 4 tick */
    private static final int ABSORPTION_DURATION = 4;

    /**
     * 在最终伤害结算后调整数值（LivingDamageEvent 的 amount 已是护甲/吸收计算后的最终值）。
     */
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        Entity attacker = event.getSource().getEntity();

        // 1) 银系工具 / 带银特质的原版工具 → 吸血鬼：最终伤害 ×档位倍率
        VampireTier targetTier = VampireTier.of(target);
        if (targetTier != null && attacker instanceof Player player) {
            ItemStack held = player.getMainHandItem();
            if (isSilverTool(held) || SilverTrait.isActive(held, player.level())) {
                event.setAmount(event.getAmount() * targetTier.silverDamageMultiplier);
            }
        }

        // 4) 吸血鬼攻击穿齐银甲的生物 → 荆棘反伤，概率/伤害按档位。
        //    走原版 thorns 伤害源（受吸血鬼护甲减免、可被保护附魔抵消），仅服务端执行。
        //    反伤自身也会触发本事件，但那时 target=吸血鬼、attacker=银甲穿戴者（非吸血鬼），不会递归。
        VampireTier attackerTier = attacker instanceof LivingEntity living ? VampireTier.of(living) : null;
        if (attackerTier != null && SilverArmorUtil.isSilverProtected(target)
            && target.level() instanceof ServerLevel serverLevel) {
            if (target.getRandom().nextFloat() < attackerTier.thornsChance) {
                ((LivingEntity) attacker).hurt(
                    serverLevel.damageSources().thorns(target), attackerTier.thornsDamage);
            }
        }
    }

    /**
     * 在受伤前处理：银甲吸收 + 银剑施加抑制吸血。
     * 用 LivingHurtEvent（伤害计算之前）保证吸收盾可在本次生效、
     * 抑制吸血在本次伤害判定前就位。
     */
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        Entity attacker = event.getSource().getEntity();

        // 2) 玩家受银保护被吸血鬼攻击 → 获得伤害吸收（点数按档位：下级 8 点=等级 II / 高级 4 点=等级 I）
        VampireTier attackerTier = attacker instanceof LivingEntity living ? VampireTier.of(living) : null;
        if (target instanceof Player player && attackerTier != null) {
            if (SilverArmorUtil.isSilverProtected(player)) {
                int amplifier = Math.max(0, (int) (attackerTier.absorptionAmount / 4.0F) - 1);
                player.addEffect(new MobEffectInstance(
                    MobEffects.ABSORPTION, ABSORPTION_DURATION, amplifier));
            }
        }

        // 3) 银剑 / 带银特质的原版工具命中吸血鬼 → 施加「抑制吸血」（时长按档位）
        VampireTier targetTier = VampireTier.of(target);
        if (targetTier != null && attacker instanceof Player player) {
            ItemStack held = player.getMainHandItem();
            if (held.is(EndReverie.SILVER_SWORD.get()) || SilverTrait.isActive(held, player.level())) {
                target.addEffect(new MobEffectInstance(
                    VampireEffects.SUPPRESS_LIFESTEAL.getHolder().orElseThrow(),
                    targetTier.suppressLifestealTicks));
            }
        }
    }

    /** 手持物是否为银系工具之一 */
    private static boolean isSilverTool(ItemStack stack) {
        for (RegistryObject<Item> tool : SILVER_TOOLS) {
            if (stack.is(tool.get())) {
                return true;
            }
        }
        return false;
    }

    private VampireEvents() {}
}
