package io.github.dasylound.end_reverie;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

import java.util.List;
import java.util.Optional;

// The value here should match an entry in the META-INF/mods.toml file
@Mod(EndReverie.MODID)
public final class EndReverie {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "end_reverie";
    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();
    // Create a Deferred Register to hold Blocks which will all be registered under the "end_reverie" namespace
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    // Create a Deferred Register to hold Items which will all be registered under the "end_reverie" namespace
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    // Create a Deferred Register to hold CreativeModeTabs which will all be registered under the "end_reverie" namespace
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // 重实木：9 压 1 的致密木头，比原木更硬、更难挖、难燃耐烧、可作燃料
    public static final RegistryObject<Block> DENSE_TIMBER = BLOCKS.register("dense_timber",
        () -> new DenseTimberBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("dense_timber"))
            .mapColor(MapColor.WOOD)
            .strength(4.0f, 6.0f)              // 硬度 4（原木 2.0 的 2 倍），爆炸抗性 6
            .sound(SoundType.WOOD)             // 声音：木头
            .requiresCorrectToolForDrops()     // 需要正确的工具（斧头）才能掉落
        )
    );
    public static final RegistryObject<Item> DENSE_TIMBER_ITEM = ITEMS.register("dense_timber",
        () -> new DenseTimberItem(DENSE_TIMBER.get(), new Item.Properties().setId(ITEMS.key("dense_timber")))
    );

    // 良田：套原版农田，作物产量翻倍，干旱后变回普通湿农田
    public static final RegistryObject<Block> RICH_SOIL = BLOCKS.register("rich_soil",
        () -> new RichSoilBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FARMLAND)
            .setId(BLOCKS.key("rich_soil"))
        )
    );
    public static final RegistryObject<Item> RICH_SOIL_ITEM = ITEMS.register("rich_soil",
        () -> new BlockItem(RICH_SOIL.get(), new Item.Properties().setId(ITEMS.key("rich_soil")))
    );

    // 使徒之剑：伤害额外 +100（玩家基础 1 + 100 = 101），可格挡且不会被破盾
    public static final RegistryObject<Item> SWORD_OF_APOSTLES = ITEMS.register("sword_of_apostles",
        () -> new Item(new Item.Properties()
            .setId(ITEMS.key("sword_of_apostles"))
            .sword(ToolMaterial.NETHERITE, 100.0F, -2.4F)  // 剑功能 + 伤害加成 100（额外 +100）
            .durability(2031)                              // 下界合金级耐久
            .fireResistant()
            .component(DataComponents.BLOCKS_ATTACKS, new BlocksAttacks(
                0.25F,                                     // 格挡延迟（秒）
                0.0F,                                      // 破盾冷却缩放：0 = 永远不会被破盾
                List.of(new BlocksAttacks.DamageReduction(90.0F, Optional.empty(), 0.0F, 1.0F)), // 正面 90° 减伤
                new BlocksAttacks.ItemDamageFunction(0.0F, 1.0F, 1.0F), // 格挡掉耐久
                Optional.of(DamageTypeTags.BYPASSES_SHIELD), // 穿盾伤害仍可绕过
                Optional.of(SoundEvents.SHIELD_BLOCK),
                Optional.of(SoundEvents.SHIELD_BREAK)
            ))
        )
    );

    // 摧枯朽木：木镐损坏时可能掉落的材料
    public static final RegistryObject<Item> DECAYED_WOOD = ITEMS.register("decayed_wood",
        () -> new Item(new Item.Properties().setId(ITEMS.key("decayed_wood")))
    );

    // 影化粉：末影风格的材料（神匠）
    public static final RegistryObject<Item> SHADOW_POWDER = ITEMS.register("shadow_powder",
        () -> new Item(new Item.Properties().setId(ITEMS.key("shadow_powder")))
    );

    // 黑曜之泪：黑曜石风格的泪滴材料（神匠）
    public static final RegistryObject<Item> OBSIDIAN_TEAR = ITEMS.register("obsidian_tear",
        () -> new Item(new Item.Properties().setId(ITEMS.key("obsidian_tear")))
    );

    // 活髓之柄：砂轮用 2 骨头 + 1 燧石研磨得到的材料（神匠）
    public static final RegistryObject<Item> LIVING_MARROW_HANDLE = ITEMS.register("living_marrow_handle",
        () -> new Item(new Item.Properties().setId(ITEMS.key("living_marrow_handle")))
    );

    // 新末终端：5×5 工作台（自定义配方系统），方块与物品
    public static final RegistryObject<Block> REVERIE_TERMINAL_BLOCK = BLOCKS.register("reverie_terminal",
        () -> new io.github.dasylound.end_reverie.terminal.ReverieTerminalBlock(
            BlockBehaviour.Properties.of()
                .setId(BLOCKS.key("reverie_terminal"))
                .mapColor(MapColor.STONE)
                .strength(3.0f, 6.0f)
                .sound(SoundType.STONE)
                .requiresCorrectToolForDrops()
        )
    );
    public static final RegistryObject<Item> REVERIE_TERMINAL_ITEM = ITEMS.register("reverie_terminal",
        () -> new BlockItem(REVERIE_TERMINAL_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("reverie_terminal")))
    );

    /** 取本模组的命名空间 ID。 */
    public static net.minecraft.resources.Identifier id(String path) {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(MODID, path);
    }

    // End Reverie 主栏：方块与杂项，图标用重实木
    public static final RegistryObject<CreativeModeTab> END_REVERIE_TAB = CREATIVE_MODE_TABS.register("end_reverie_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.end_reverie.tab"))
            .icon(() -> DENSE_TIMBER_ITEM.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(DENSE_TIMBER_ITEM.get());
                output.accept(RICH_SOIL_ITEM.get());
                output.accept(REVERIE_TERMINAL_ITEM.get());
            }).build());

    // 新末神匠：武器与工具专用栏，图标用使徒之剑
    public static final RegistryObject<CreativeModeTab> END_REVERIE_FORGE_TAB = CREATIVE_MODE_TABS.register("end_reverie_forge_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.end_reverie.forge_tab"))
            .icon(() -> SWORD_OF_APOSTLES.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(SWORD_OF_APOSTLES.get());
                output.accept(DECAYED_WOOD.get());
                output.accept(SHADOW_POWDER.get());
                output.accept(OBSIDIAN_TEAR.get());
                output.accept(LIVING_MARROW_HANDLE.get());
            }).build());

    public EndReverie(FMLJavaModLoadingContext context) {
        var modBusGroup = context.getModBusGroup();

        // Register the commonSetup method for modloading
        FMLCommonSetupEvent.getBus(modBusGroup).addListener(this::commonSetup);

        // Register the Deferred Register to the mod event bus so blocks get registered
        BLOCKS.register(modBusGroup);
        // Register the Deferred Register to the mod event bus so items get registered
        ITEMS.register(modBusGroup);
        // Register the Deferred Register to the mod event bus so tabs get registered
        CREATIVE_MODE_TABS.register(modBusGroup);

        // 新末终端：配方类型、序列化器、菜单、方块实体
        io.github.dasylound.end_reverie.terminal.EndReverieTerminalRegisters.RECIPE_TYPES.register(modBusGroup);
        io.github.dasylound.end_reverie.terminal.EndReverieTerminalRegisters.RECIPE_SERIALIZERS.register(modBusGroup);
        io.github.dasylound.end_reverie.terminal.EndReverieTerminalRegisters.MENU_TYPES.register(modBusGroup);
        io.github.dasylound.end_reverie.terminal.EndReverieTerminalRegisters.BLOCK_ENTITY_TYPES.register(modBusGroup);

        // Register the item to a creative tab
        BuildCreativeModeTabContentsEvent.BUS.addListener(EndReverie::addCreative);

        // 注册事件监听（良田作物产量翻倍 + 木镐挖坏掉落，都走方块破坏事件）
        BlockEvent.BreakEvent.BUS.addListener(ModEvents::onBreakCrop);
        BlockEvent.BreakEvent.BUS.addListener(ModEvents::onWoodenPickaxeBreak);

        // 砂轮配方（2 骨头 + 1 燧石 -> 活髓之柄）
        GrindstoneEvent.OnPlaceItem.BUS.addListener(GrindstoneEvents::onGrindstonePlace);

        // Register our mod's ForgeConfigSpec so that Forge can create and load the config file for us
        context.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // Some common setup code
        LOGGER.info("HELLO FROM COMMON SETUP");

        if (Config.logDirtBlock)
            LOGGER.info("DIRT BLOCK >> {}", ForgeRegistries.BLOCKS.getKey(Blocks.DIRT));

        LOGGER.info(Config.magicNumberIntroduction + Config.magicNumber);

        Config.items.forEach((item) -> LOGGER.info("ITEM >> {}", item.toString()));
    }

    // Add blocks to the building blocks tab
    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(DENSE_TIMBER_ITEM);
        }
    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            // Some client setup code
            LOGGER.info("HELLO FROM CLIENT SETUP");
            LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());

            // 绑定新末终端的 GUI
            event.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(
                io.github.dasylound.end_reverie.terminal.EndReverieTerminalRegisters.REVERIE_TERMINAL_MENU.get(),
                io.github.dasylound.end_reverie.terminal.ReverieTerminalScreen::new));
        }
    }
}
