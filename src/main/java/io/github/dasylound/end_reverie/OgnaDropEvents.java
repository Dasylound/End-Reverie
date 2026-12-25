package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 海龙欧格娜掉落物：
 * - 海龙鳞片 3~4 片（必掉）
 * - 欧格娜之角 50% 概率 1 个（每只至多 1 个）
 * - 龙筋 2~3 个（必掉）
 * - 古希法路莎之齿 70% 概率 1~2 个（每只至多 2 个）
 */
public final class OgnaDropEvents {
    private static final float OGNA_HORN_CHANCE = 0.50F;
    private static final float TOOTH_CHANCE = 0.70F;

    private OgnaDropEvents() {}

    public static void onOgnaDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(victim instanceof OgnaEntity)) return;

        double x = victim.getX();
        double y = victim.getY();
        double z = victim.getZ();

        // 海龙鳞片：3~4 片
        int scaleCount = 3 + victim.getRandom().nextInt(2);
        event.getDrops().add(new ItemEntity(victim.level(), x, y, z,
            new ItemStack(EndReverie.OGNA_SCALE.get(), scaleCount)));

        // 欧格娜之角：50% 概率，每只海龙至多 1 个
        if (victim.getRandom().nextFloat() < OGNA_HORN_CHANCE) {
            event.getDrops().add(new ItemEntity(victim.level(), x, y, z,
                new ItemStack(EndReverie.OGNA_HORN.get(), 1)));
        }

        // 龙筋：2~3 个，必掉
        int sinewCount = 2 + victim.getRandom().nextInt(2);
        event.getDrops().add(new ItemEntity(victim.level(), x, y, z,
            new ItemStack(EndReverie.DRAGON_SINEW.get(), sinewCount)));

        // 古希法路莎之齿：70% 概率 1~2 个，每只海龙至多 2 个
        if (victim.getRandom().nextFloat() < TOOTH_CHANCE) {
            int toothCount = 1 + victim.getRandom().nextInt(2);
            event.getDrops().add(new ItemEntity(victim.level(), x, y, z,
                new ItemStack(EndReverie.GUSHIFARUSHA_TOOTH.get(), toothCount)));
        }
    }
}
