package io.github.dasylound.end_reverie;

import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.client.gui.screens.recipebook.SearchRecipeBookCategory;

import java.util.List;

/**
 * 炼狱厨子的 GUI：照搬原版熔炉 Screen，仅把背景贴图换成自定义图（end_reverie:textures/gui/infernal_chef.png）。
 * 火焰/进度动画沿用原版精灵，配方书签页沿用原版熔炉的四个分类。
 */
public class InfernalChefScreen extends AbstractFurnaceScreen<InfernalChefMenu> {

    private static final Identifier TEXTURE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "textures/gui/infernal_chef.png");
    private static final Identifier LIT_PROGRESS_SPRITE =
        Identifier.withDefaultNamespace("container/furnace/lit_progress");
    private static final Identifier BURN_PROGRESS_SPRITE =
        Identifier.withDefaultNamespace("container/furnace/burn_progress");
    private static final Component FILTER_NAME =
        Component.translatable("gui.recipebook.toggleRecipes.smeltable");
    private static final List<RecipeBookComponent.TabInfo> TABS = List.of(
        new RecipeBookComponent.TabInfo(SearchRecipeBookCategory.FURNACE),
        new RecipeBookComponent.TabInfo(Items.PORKCHOP, RecipeBookCategories.FURNACE_FOOD),
        new RecipeBookComponent.TabInfo(Items.STONE, RecipeBookCategories.FURNACE_BLOCKS),
        new RecipeBookComponent.TabInfo(Items.LAVA_BUCKET, Items.EMERALD, RecipeBookCategories.FURNACE_MISC)
    );

    public InfernalChefScreen(InfernalChefMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FILTER_NAME, TEXTURE, LIT_PROGRESS_SPRITE, BURN_PROGRESS_SPRITE, TABS);
    }
}
