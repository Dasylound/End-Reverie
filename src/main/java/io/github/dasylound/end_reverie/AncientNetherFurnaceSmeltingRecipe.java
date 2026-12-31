package io.github.dasylound.end_reverie;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;

/**
 * 末狱亘古之炉专用烧炼配方：JSON 与原版熔炼完全一致，但只有亘古之炉识别，
 * 原版熔炉 / 高炉 / 烟熏炉都读不到该配方类型。
 */
public class AncientNetherFurnaceSmeltingRecipe extends SmeltingRecipe {

    public AncientNetherFurnaceSmeltingRecipe(String group, CookingBookCategory category,
                                              Ingredient ingredient, ItemStack result,
                                              float experience, int cookingTime) {
        super(group, category, ingredient, result, experience, cookingTime);
    }

    @Override
    public RecipeSerializer<SmeltingRecipe> getSerializer() {
        return EndReverie.ANCIENT_FURNACE_SMELTING_SERIALIZER.get();
    }

    @Override
    public RecipeType<SmeltingRecipe> getType() {
        return EndReverie.ANCIENT_FURNACE_SMELTING.get();
    }
}
