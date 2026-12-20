package io.github.dasylound.end_reverie.terminal;

import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** 新末终端相关的注册表：自定义配方类型、序列化器、菜单类型。 */
public final class EndReverieTerminalRegisters {
    private EndReverieTerminalRegisters() {}

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
        DeferredRegister.create(Registries.RECIPE_TYPE, EndReverie.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
        DeferredRegister.create(Registries.RECIPE_SERIALIZER, EndReverie.MODID);
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
        DeferredRegister.create(Registries.MENU, EndReverie.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, EndReverie.MODID);

    @SuppressWarnings("unchecked")
    public static final RegistryObject<RecipeType<ReverieTerminalRecipe>> REVERIE_TERMINAL_RECIPE_TYPE =
        RECIPE_TYPES.register("reverie_terminal", () ->
            (RecipeType<ReverieTerminalRecipe>) (RecipeType<?>) RecipeType.simple(
                io.github.dasylound.end_reverie.EndReverie.id("reverie_terminal")));

    public static final RegistryObject<ReverieTerminalRecipe.Serializer> REVERIE_TERMINAL_SERIALIZER =
        RECIPE_SERIALIZERS.register("reverie_terminal", ReverieTerminalRecipe.Serializer::new);

    public static final RegistryObject<MenuType<ReverieTerminalMenu>> REVERIE_TERMINAL_MENU =
        MENU_TYPES.register("reverie_terminal", () ->
            new MenuType<>(ReverieTerminalMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));

    public static final RegistryObject<BlockEntityType<ReverieTerminalBlockEntity>> REVERIE_TERMINAL_BLOCK_ENTITY =
        BLOCK_ENTITY_TYPES.register("reverie_terminal", () ->
            new BlockEntityType<>(ReverieTerminalBlockEntity::new,
                java.util.Set.of(io.github.dasylound.end_reverie.EndReverie.REVERIE_TERMINAL_BLOCK.get())));
}
