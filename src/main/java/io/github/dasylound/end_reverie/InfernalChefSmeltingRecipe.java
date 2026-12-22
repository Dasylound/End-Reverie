package io.github.dasylound.end_reverie;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;

/**
 * 炼狱厨子专用烧炼配方：JSON 格式与原版熔炼一致，但只在炼狱厨子里生效，
 * 原版熔炉 / 高炉 / 烟熏炉都读不到这一类型。
 */
public class InfernalChefSmeltingRecipe extends SmeltingRecipe {

    public InfernalChefSmeltingRecipe(String group, CookingBookCategory category,
                                      Ingredient ingredient, ItemStack result,
                                      float experience, int cookingTime) {
        super(group, category, ingredient, result, experience, cookingTime);
    }

    @Override
    public RecipeSerializer<SmeltingRecipe> getSerializer() {
        return EndReverie.INFERNAL_CHEF_SMELTING_SERIALIZER.get();
    }

    @Override
    public RecipeType<SmeltingRecipe> getType() {
        return EndReverie.INFERNAL_CHEF_SMELTING.get();
    }
}
