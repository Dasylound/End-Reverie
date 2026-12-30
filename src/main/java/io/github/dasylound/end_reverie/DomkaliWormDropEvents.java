package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 多姆卡利虫掉落：击杀野外的（未驯服）多姆卡利虫必掉 1 根多姆卡利之杖。
 * 已驯服的虫死亡不掉落（避免反复召唤刷杖）。
 */
public final class DomkaliWormDropEvents {

    private DomkaliWormDropEvents() {
    }

    public static void onDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        if (!(victim instanceof DomkaliWormEntity worm)) {
            return;
        }
        if (worm.isTamedWorm()) {
            return;
        }
        event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(),
            new ItemStack(EndReverie.DOMKALI_STAFF.get())));
    }
}
