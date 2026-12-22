package io.github.dasylound.end_reverie;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * 活髓之柄：可作为熔炉燃料（1600 tick = 80 秒，与煤炭一致）。
 * 砂轮用 2 骨头 + 1 燧石研磨得到，也是烧炼银骨的专用燃料。
 */
public class LivingMarrowHandleItem extends Item {
    public LivingMarrowHandleItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getBurnTime(ItemStack itemStack, RecipeType<?> recipeType) {
        return 1600;
    }
}
