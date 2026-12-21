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
 * 下级吸血鬼相关的伤害事件处理：
 * 1. 全部银系工具对下级吸血鬼造成最终伤害 ×1.5
 * 2. 玩家穿齐 4 件银甲被下级吸血鬼攻击时，获得伤害吸收效果（8 点/60 秒）
 * 3. 银剑命中下级吸血鬼后施加「抑制吸血」效果（30 秒）
 * 4. 吸血鬼攻击穿齐银甲的生物时，30% 概率触发荆棘 II 反伤（3 点，走原版荆棘伤害源）
 *
 * 吸血回血本身在 {@link LowerVampireEntity#doHurtTarget} 中实现。
 */
public final class VampireEvents {

    // 银系工具集合（武器 + 采集工具，共 6 件）
    private static final RegistryObject<Item>[] SILVER_TOOLS = new RegistryObject[]{
        EndReverie.SILVER_SWORD, EndReverie.SILVER_AXE, EndReverie.SILVER_PICKAXE,
        EndReverie.SILVER_SHOVEL, EndReverie.SILVER_HOE, EndReverie.SILVER_SPEAR
    };

    /** 银剑命中后「抑制吸血」持续 30 秒 = 600 tick */
    private static final int SUPPRESS_DURATION = 600;
    /** 伤害吸收效果：8 点（4 颗心）对应等级 I，持续 60 秒 = 1200 tick */
    private static final int ABSORPTION_DURATION = 1200;
    private static final int ABSORPTION_AMPLIFIER = 0;

    /** 荆棘 II：30% 概率触发，反弹 3 点伤害（1.5 心） */
    private static final float THORNS_CHANCE = 0.30F;
    private static final float THORNS_DAMAGE = 3.0F;

    /**
     * 在最终伤害结算后调整数值（LivingDamageEvent 的 amount 已是护甲/吸收计算后的最终值）。
     */
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        Entity attacker = event.getSource().getEntity();

        // 1) 银系工具 → 下级吸血鬼：最终伤害 ×1.5
        if (target instanceof LowerVampireEntity && attacker instanceof Player player) {
            ItemStack held = player.getMainHandItem();
            if (isSilverTool(held)) {
                event.setAmount(event.getAmount() * 1.5F);
            }
        }

        // 4) 吸血鬼攻击穿齐银甲的生物 → 荆棘 II 反伤：30% 概率反弹 3 点伤害给吸血鬼。
        //    走原版 thorns 伤害源（受吸血鬼护甲减免、可被保护附魔抵消），仅服务端执行。
        //    放在 LivingDamageEvent（伤害已结算）避免影响本次伤害数值；
        //    反伤自身也会触发本事件，但那时 target=吸血鬼、attacker=银甲穿戴者（非吸血鬼），不会递归。
        if (attacker instanceof LowerVampireEntity && SilverArmorUtil.isWearingFullSilverArmor(target)
            && target.level() instanceof ServerLevel serverLevel) {
            if (target.getRandom().nextFloat() < THORNS_CHANCE) {
                ((LowerVampireEntity) attacker).hurt(
                    serverLevel.damageSources().thorns(target), THORNS_DAMAGE);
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

        // 2) 玩家穿齐银甲被下级吸血鬼攻击 → 获得伤害吸收（8 点/60 秒）
        if (target instanceof Player player && attacker instanceof LowerVampireEntity) {
            if (isWearingFullSilverArmor(player)) {
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, ABSORPTION_DURATION, ABSORPTION_AMPLIFIER));
            }
        }

        // 3) 银剑命中下级吸血鬼 → 施加抑制吸血 30 秒
        if (target instanceof LowerVampireEntity && attacker instanceof Player player) {
            ItemStack held = player.getMainHandItem();
            if (held.is(EndReverie.SILVER_SWORD.get())) {
                target.addEffect(new MobEffectInstance(
                    VampireEffects.SUPPRESS_LIFESTEAL.getHolder().orElseThrow(), SUPPRESS_DURATION));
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

    /** 是否穿齐 4 件银甲（头/胸/腿/靴），委托公共工具 */
    private static boolean isWearingFullSilverArmor(LivingEntity entity) {
        return SilverArmorUtil.isWearingFullSilverArmor(entity);
    }

    private VampireEvents() {}
}
