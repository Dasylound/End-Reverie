package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 海怪图洛美罗掉落物：怪力腕足 1~2 个（必掉）。
 */
public final class TulomeroDropEvents {
    private TulomeroDropEvents() {}

    public static void onTulomeroDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(victim instanceof TulomeroEntity)) return;

        int count = 1 + victim.getRandom().nextInt(2);
        event.getDrops().add(new ItemEntity(victim.level(),
            victim.getX(), victim.getY(), victim.getZ(),
            new ItemStack(EndReverie.MIGHTY_TENTACLE.get(), count)));
    }
}
