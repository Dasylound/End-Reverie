package io.github.dasylound.end_reverie;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;

/**
 * 重实木物品：可作为熔炉燃料，燃烧时间较长（原版木头 300 tick，这里 600 tick = 30 秒）。
 */
public class DenseTimberItem extends BlockItem {
    public DenseTimberItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public int getBurnTime(ItemStack itemStack, RecipeType<?> recipeType) {
        return 600;
    }
}
