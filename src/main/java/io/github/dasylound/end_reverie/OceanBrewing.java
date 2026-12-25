package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent;

/**
 * 海洋药水酿造：粗制药水 + 海洋药引 → 海洋药水。
 * 海洋药引由 海龙鳞片 + 欧格娜之角 + 影化粉 无序合成。
 * 同时注册原版 PotionBrewing 混合表配方与 Forge 自定义配方兜底，
 * 保证酿造台、配方书与服务端逻辑一致。
 */
public final class OceanBrewing {
    private OceanBrewing() {}

    public static void register(BrewingRecipeRegisterEvent event) {
        var ingredient = EndReverie.OCEAN_BREW_BASE.get();
        var holder = EndReverie.OCEAN_POTION.getHolder();
        EndReverie.logInfo("[OceanBrewing] register event fired, ingredient=" + ingredient + ", potionHolder=" + holder.isPresent());
        if (holder.isPresent()) {
            // 原版混合表：粗制药水 + 海洋药引 -> 海洋药水
            event.getBuilder().addMix(Potions.AWKWARD, ingredient, holder.get());
            EndReverie.logInfo("[OceanBrewing] vanilla mix registered: awkward + ocean_brew_base -> ocean_potion");
        }
        // Forge 自定义配方兜底（兼容任何只走 IBrewingRecipe 的逻辑）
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
                var potionHolder = EndReverie.OCEAN_POTION.getHolder();
                if (potionHolder.isEmpty()) {
                    EndReverie.logInfo("[OceanBrewing] getOutput: potion holder missing");
                    return ItemStack.EMPTY;
                }
                return PotionContents.createItemStack(Items.POTION, potionHolder.get());
            }
        });
    }
}
