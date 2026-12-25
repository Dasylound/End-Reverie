package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 狂暴末影人的稀有掉落：极低概率（2%）直接掉 1 份影化粉，
 * 作为「末影珍珠 → 研钵 → 末影粉 → 影化粉」主链路之外的捷径。
 * 原版末影珍珠掉落由父类 EnderMan 的战利品表负责，不受影响。
 */
public final class FrenziedEndermanDropEvents {

    private static final float SHADOW_POWDER_CHANCE = 0.02F;

    public static void onFrenziedEndermanDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim instanceof FrenziedEnderManEntity) || victim.level().isClientSide()) {
            return;
        }
        if (victim.getRandom().nextFloat() < SHADOW_POWDER_CHANCE) {
            event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(),
                new ItemStack(EndReverie.SHADOW_POWDER.get())));
        }
    }

    private FrenziedEndermanDropEvents() {}
}
