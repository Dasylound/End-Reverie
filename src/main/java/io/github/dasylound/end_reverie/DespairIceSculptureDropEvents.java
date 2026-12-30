package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/** 绝望冰雕掉落物：霜降石角，50% 概率 1 个。 */
public final class DespairIceSculptureDropEvents {

    private static final float FROST_HORN_CHANCE = 0.50F;

    private DespairIceSculptureDropEvents() {}

    public static void onDrops(LivingDropsEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getEntity() instanceof DespairIceSculptureEntity sculpture)) return;
        if (sculpture.getRandom().nextFloat() < FROST_HORN_CHANCE) {
            event.getDrops().add(new ItemEntity(sculpture.level(), sculpture.getX(), sculpture.getY(), sculpture.getZ(),
                new ItemStack(EndReverie.FROST_HORN.get())));
        }
    }
}
