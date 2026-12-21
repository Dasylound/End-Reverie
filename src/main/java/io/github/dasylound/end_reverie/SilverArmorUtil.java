package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/**
 * 银甲套判定工具：判断一个生物是否穿齐 4 件银甲（头/胸/腿/靴）。
 * 供吸血鬼的荆棘反伤、攻速削减、追踪范围削减、伤害吸收等逻辑共用。
 */
public final class SilverArmorUtil {

    /** 生物是否穿齐 4 件银甲 */
    public static boolean isWearingFullSilverArmor(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(EndReverie.SILVER_HELMET.get())
            && entity.getItemBySlot(EquipmentSlot.CHEST).is(EndReverie.SILVER_CHESTPLATE.get())
            && entity.getItemBySlot(EquipmentSlot.LEGS).is(EndReverie.SILVER_LEGGINGS.get())
            && entity.getItemBySlot(EquipmentSlot.FEET).is(EndReverie.SILVER_BOOTS.get());
    }

    private SilverArmorUtil() {}
}
