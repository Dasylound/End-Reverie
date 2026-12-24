package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent;

/**
 * 怪力药水酿造：粗制药水 + 怪力药引 → 怪力药水。
 * 怪力药引由 怪力腕足 + 野性指爪 + 银粉 无序合成，
 * 从而把三种材料一起组合进粗制药水。
 */
public final class MightyBrewing {
    private MightyBrewing() {}

    public static void register(BrewingRecipeRegisterEvent event) {
        event.addRecipe(new IBrewingRecipe() {
            @Override
            public boolean isInput(ItemStack input) {
                if (!input.is(Items.POTION)) return false;
                PotionContents contents = input.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                return contents.is(Potions.AWKWARD);
            }

            @Override
            public boolean isIngredient(ItemStack ingredient) {
                return ingredient.is(EndReverie.MIGHTY_BREW_BASE.get());
            }

            @Override
            public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
                if (!isInput(input) || !isIngredient(ingredient)) return ItemStack.EMPTY;
                var holder = EndReverie.MIGHTY_POTION.getHolder();
                if (holder.isEmpty()) return ItemStack.EMPTY;
                return PotionContents.createItemStack(Items.POTION, holder.get());
            }
        });
    }
}
