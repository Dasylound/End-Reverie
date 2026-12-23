package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 吸血鬼掉落物：
 * - 吸血鬼之心：下级吸血鬼、高级吸血鬼通用掉落（100% 掉落 1 个）。
 * - 该隐族石板：仅高级吸血鬼 20% 概率掉落 1 个。
 * - 血封眼眸：仅高级吸血鬼 5% 概率掉落 1 个。
 */
public final class VampireDropEvents {

    private static final float CAIN_TABLET_CHANCE = 0.20F;
    private static final float BLOOD_SEALED_EYES_CHANCE = 0.05F;

    public static void onVampireDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        boolean isLower = victim instanceof LowerVampireEntity;
        boolean isAdvanced = victim instanceof AdvancedVampireEntity;
        if (!isLower && !isAdvanced) return;

        double x = victim.getX();
        double y = victim.getY();
        double z = victim.getZ();
        event.getDrops().add(new ItemEntity(
            victim.level(), x, y, z, new ItemStack(EndReverie.VAMPIRE_HEART.get())));

        if (isAdvanced && victim.getRandom().nextFloat() < CAIN_TABLET_CHANCE) {
            event.getDrops().add(new ItemEntity(
                victim.level(), x, y, z, new ItemStack(EndReverie.CAIN_TABLET.get())));
        }
        if (isAdvanced && victim.getRandom().nextFloat() < BLOOD_SEALED_EYES_CHANCE) {
            event.getDrops().add(new ItemEntity(
                victim.level(), x, y, z, new ItemStack(EndReverie.BLOOD_SEALED_EYES.get())));
        }
    }

    private VampireDropEvents() {}
}
