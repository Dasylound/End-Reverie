package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

/**
 * 狼人与石像鬼掉落物，各项独立判定，因此一次击杀可同时掉落多种。
 * 狼人：都蓝眼眸 10%、野性指爪 50%、狼人皮毛 100%。
 * 石像鬼：石像鬼之核 20%、石像鬼之角 80%。
 */
public final class WerewolfGargoyleDropEvents {

    private static final float AZURE_EYES_CHANCE = 0.10F;
    private static final float WILD_CLAWS_CHANCE = 0.50F;
    private static final float GARGOYLE_CORE_CHANCE = 0.20F;
    private static final float GARGOYLE_HORN_CHANCE = 0.80F;

    public static void onMonsterDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        boolean isWerewolf = victim instanceof WerewolfEntity;
        boolean isGargoyle = victim instanceof GargoyleEntity;
        if (!isWerewolf && !isGargoyle) return;

        double x = victim.getX();
        double y = victim.getY();
        double z = victim.getZ();

        if (isWerewolf) {
            dropIfChance(event, victim, EndReverie.AZURE_EYES.get(), x, y, z, AZURE_EYES_CHANCE);
            dropIfChance(event, victim, EndReverie.WILD_CLAWS.get(), x, y, z, WILD_CLAWS_CHANCE);
            dropIfChance(event, victim, EndReverie.WEREWOLF_FUR.get(), x, y, z, 1.0F);
        } else {
            dropIfChance(event, victim, EndReverie.GARGOYLE_CORE.get(), x, y, z, GARGOYLE_CORE_CHANCE);
            dropIfChance(event, victim, EndReverie.GARGOYLE_HORN.get(), x, y, z, GARGOYLE_HORN_CHANCE);
        }
    }

    private static void dropIfChance(LivingDropsEvent event, LivingEntity victim,
                                     Item item, double x, double y, double z, float chance) {
        if (chance >= 1.0F || victim.getRandom().nextFloat() < chance) {
            event.getDrops().add(new ItemEntity(victim.level(), x, y, z, new ItemStack(item)));
        }
    }

    private WerewolfGargoyleDropEvents() {}
}
