package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 银甲套判定工具：判断一个生物是否受到「银保护」。
 * 两种来源（任一满足即可）：
 * 1. 穿齐 4 件本模组银甲（头/胸/腿/靴）；
 * 2. 4 个护甲槽位都带「活跃银特质」（原版盔甲被银粉临时附魔，整套才生效）。
 *
 * 供吸血鬼的荆棘反伤、攻速削减、追踪范围削减、伤害吸收等逻辑共用。
 */
public final class SilverArmorUtil {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** 生物是否穿齐 4 件本模组银甲 */
    public static boolean isWearingFullSilverArmor(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(EndReverie.SILVER_HELMET.get())
            && entity.getItemBySlot(EquipmentSlot.CHEST).is(EndReverie.SILVER_CHESTPLATE.get())
            && entity.getItemBySlot(EquipmentSlot.LEGS).is(EndReverie.SILVER_LEGGINGS.get())
            && entity.getItemBySlot(EquipmentSlot.FEET).is(EndReverie.SILVER_BOOTS.get());
    }

    /** 生物是否 4 个护甲槽位都带活跃银特质（原版盔甲整套被银粉附魔） */
    public static boolean isWearingFullSilverTraitArmor(LivingEntity entity) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty() || !SilverTrait.isActive(stack, entity.level())) {
                return false;
            }
        }
        return true;
    }

    /** 生物是否受到银保护：整套银甲 或 整套银特质盔甲 */
    public static boolean isSilverProtected(LivingEntity entity) {
        return isWearingFullSilverArmor(entity) || isWearingFullSilverTraitArmor(entity);
    }

    private SilverArmorUtil() {}
}
