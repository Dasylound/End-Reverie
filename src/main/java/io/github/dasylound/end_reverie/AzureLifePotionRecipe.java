package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent;

/**
 * 酿造台配方：下方放粗制药水、上方放都蓝眼眸，炼成苍蓝生命药水。
 * 走 Forge 的 IBrewingRecipe（Ingredient 无法表达 POTION_CONTENTS 组件）。
 */
public final class AzureLifePotionRecipe implements IBrewingRecipe {
    private AzureLifePotionRecipe() {}

    public static void register(BrewingRecipeRegisterEvent event) {
        event.addRecipe(new AzureLifePotionRecipe());
    }

    private static boolean isAwkwardPotion(ItemStack stack) {
        return stack.is(Items.POTION)
            && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.AWKWARD);
    }

    @Override
    public boolean isInput(ItemStack input) {
        return isAwkwardPotion(input);
    }

    @Override
    public boolean isIngredient(ItemStack ingredient) {
        return ingredient.is(EndReverie.AZURE_EYES.get());
    }

    @Override
    public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
        if (!isIngredient(ingredient)) return ItemStack.EMPTY;
        if (isAwkwardPotion(input)) {
            return new ItemStack(EndReverie.AZURE_LIFE_POTION.get());
        }
        // 材料是本模组的，但这一槽不是粗制药水：原样保留，避免酿造台清空其它槽
        return input;
    }
}
