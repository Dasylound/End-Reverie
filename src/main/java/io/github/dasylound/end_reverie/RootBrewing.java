package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent;

/**
 * 根源药水酿造：粗制药水 + 根源药引 → 根源药水。
 * 根源药引由图洛美罗之眼 + 荧石粉 + 末影之眼无序合成。
 * 同时注册原版 PotionBrewing 混合表与 Forge 自定义配方兜底。
 */
public final class RootBrewing {
    private RootBrewing() {}

    public static void register(BrewingRecipeRegisterEvent event) {
        var ingredient = EndReverie.ROOT_BREW_BASE.get();
        var holder = EndReverie.ROOT_POTION.getHolder();
        EndReverie.logInfo("[RootBrewing] register event fired, ingredient=" + ingredient + ", potionHolder=" + holder.isPresent());
        if (holder.isPresent()) {
            event.getBuilder().addMix(Potions.AWKWARD, ingredient, holder.get());
            EndReverie.logInfo("[RootBrewing] vanilla mix registered: awkward + root_brew_base -> root_potion");
        }
        event.addRecipe(new IBrewingRecipe() {
            @Override
            public boolean isInput(ItemStack input) {
                if (!input.is(Items.POTION)) return false;
                PotionContents contents = input.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                return contents.is(Potions.AWKWARD);
            }

            @Override
            public boolean isIngredient(ItemStack ingredientStack) {
                return ingredientStack.is(ingredient);
            }

            @Override
            public ItemStack getOutput(ItemStack input, ItemStack ingredientStack) {
                if (!isInput(input) || !isIngredient(ingredientStack)) return ItemStack.EMPTY;
                var potionHolder = EndReverie.ROOT_POTION.getHolder();
                if (potionHolder.isEmpty()) return ItemStack.EMPTY;
                return PotionContents.createItemStack(Items.POTION, potionHolder.get());
            }
        });
    }
}
