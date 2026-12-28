package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 末影龙必掉战利品：
 * - 龙骨 1 个
 * - 扭曲龙心 1 个
 * - 影化狂鳞 2 个
 */
public final class EnderDragonDropEvents {
    private EnderDragonDropEvents() {}

    public static void onEnderDragonDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;
        if (dragon.level().isClientSide()) return;

        var level = dragon.level();
        double x = dragon.getX();
        double y = dragon.getY();
        double z = dragon.getZ();

        event.getDrops().add(new ItemEntity(level, x, y, z,
            new ItemStack(EndReverie.DRAGON_BONE.get(), 1)));
        event.getDrops().add(new ItemEntity(level, x, y, z,
            new ItemStack(EndReverie.TWISTED_DRAGON_HEART.get(), 1)));
        event.getDrops().add(new ItemEntity(level, x, y, z,
            new ItemStack(EndReverie.SHADOW_FRENZY_SCALE.get(), 2)));
    }
}
