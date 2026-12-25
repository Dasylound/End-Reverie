package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 海怪图洛美罗掉落物：
 * - 怪力腕足 1~2 个（必掉）
 * - 图洛美罗之眼 50% 概率 1 个（至多 1 个）
 * - 海怪墨囊 80% 概率 1 个（至多 1 个）
 */
public final class TulomeroDropEvents {
    private static final float EYE_CHANCE = 0.50F;
    private static final float INK_SAC_CHANCE = 0.80F;

    private TulomeroDropEvents() {}

    public static void onTulomeroDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(victim instanceof TulomeroEntity)) return;

        int tentacles = 1 + victim.getRandom().nextInt(2);
        event.getDrops().add(new ItemEntity(victim.level(),
            victim.getX(), victim.getY(), victim.getZ(),
            new ItemStack(EndReverie.MIGHTY_TENTACLE.get(), tentacles)));

        if (victim.getRandom().nextFloat() < EYE_CHANCE) {
            event.getDrops().add(new ItemEntity(victim.level(),
                victim.getX(), victim.getY(), victim.getZ(),
                new ItemStack(EndReverie.TULOMERO_EYE.get(), 1)));
        }

        if (victim.getRandom().nextFloat() < INK_SAC_CHANCE) {
            event.getDrops().add(new ItemEntity(victim.level(),
                victim.getX(), victim.getY(), victim.getZ(),
                new ItemStack(EndReverie.KRAKEN_INK_SAC.get(), 1)));
        }
    }
}
