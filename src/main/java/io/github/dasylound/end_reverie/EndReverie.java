package io.github.dasylound.end_reverie;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.UntintedParticleLeavesBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
    // 方块实体注册器
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    // 生物实体注册器
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    // 数据组件注册器（银特质：临时附魔状态）
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
        DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);
    public static final RegistryObject<DataComponentType<Long>> SILVER_TRAIT =
        DATA_COMPONENTS.register("silver_trait", () -> SilverTrait.TYPE);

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

    // ==================== 银材质定义 ====================
    // 银锭修复材料标签（银工具套与银矛共用，银锭可修复银制工具/武器）
    public static final TagKey<Item> SILVER_TOOL_MATERIALS =
        TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "silver_tool_materials"));
    // 银锭修复材料标签（银盔甲套专用，银锭可修复银制盔甲）
    public static final TagKey<Item> SILVER_ARMOR_MATERIALS =
        TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "silver_armor_materials"));
    // 银工具材料：耐久160、挖掘速度5.0（石4与铁6之间）、石级挖掘、伤害加成1.0、附魔18、银锭修复
    public static final ToolMaterial SILVER_TOOL_MATERIAL = new ToolMaterial(
        BlockTags.INCORRECT_FOR_STONE_TOOL, 160, 5.0F, 1.0F, 18, SILVER_TOOL_MATERIALS
    );
    // 银矛材料：矛伤害完全来自材料 bonus（最终伤害 = 玩家基础1 + bonus = 3.5 → bonus 2.5）
    // 附魔18、耐久160、石级挖掘、银锭修复
    public static final ToolMaterial SILVER_SPEAR_MATERIAL = new ToolMaterial(
        BlockTags.INCORRECT_FOR_STONE_TOOL, 160, 5.0F, 2.5F, 18, SILVER_TOOL_MATERIALS
    );
    public static final ResourceKey<EquipmentAsset> SILVER_EQUIPMENT_ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(MODID, "silver"));
    // 银盔甲材料：耐久基数见逐件覆写、护甲 靴2/腿4/胸5/头2、附魔18、韧性1、银锭修复、银装备资产
    public static final ArmorMaterial SILVER_ARMOR_MATERIAL = new ArmorMaterial(
        15,
        Map.of(
            ArmorType.BOOTS, 2,
            ArmorType.LEGGINGS, 4,
            ArmorType.CHESTPLATE, 5,
            ArmorType.HELMET, 2,
            ArmorType.BODY, 5
        ),
        18,
        SoundEvents.ARMOR_EQUIP_IRON,
        1.0F,
        0.0F,
        SILVER_ARMOR_MATERIALS,
        SILVER_EQUIPMENT_ASSET
    );

    // 银丝：银工具系列的后续配方材料，暂为纯材料（神匠）
    public static final RegistryObject<Item> SILVER_WIRE = ITEMS.register("silver_wire",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_wire")))
    );

    // 银粉：银丝分解产物（1 银丝 -> 3 银粉），最多堆叠 16。
    // 可像红石粉一样铺在方块顶面（装饰用，不导电）；临时银特质附魔后续接入研钵。
    public static final RegistryObject<Block> SILVER_POWDER_BLOCK = BLOCKS.register("silver_powder",
        () -> new SilverPowderBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("silver_powder"))
            .mapColor(MapColor.METAL)
            .noCollision()
            .replaceable()
            .strength(0.2F)
            .sound(SoundType.SAND)
        )
    );
    public static final RegistryObject<Item> SILVER_POWDER = ITEMS.register("silver_powder",
        () -> new SilverPowderItem(SILVER_POWDER_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("silver_powder")).stacksTo(16))
    );

    // 该隐墓土：灰黑色土壤，用原版草方块贴图把绿色改灰黑、去掉会被群系染绿的 tint。
    // 该隐墓地群系地表顶层专用；硬度/声音照搬草方块，但不像草方块那样蔓延。
    public static final RegistryObject<Block> CAIN_SOIL = BLOCKS.register("cain_soil",
        () -> new Block(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("cain_soil"))
            .mapColor(MapColor.COLOR_GRAY)
            .strength(0.6F)
            .sound(SoundType.GRAVEL)
        )
    );
    public static final RegistryObject<Item> CAIN_SOIL_ITEM = ITEMS.register("cain_soil",
        () -> new BlockItem(CAIN_SOIL.get(), new Item.Properties().setId(ITEMS.key("cain_soil")))
    );

    // ==================== 该隐木特殊树种 ====================
    // 该隐原木：桌面 model 该隐木.bbmodel 的 64×64 贴图（4 侧深红树皮 + 顶底年轮），
    // 照搬原版原木可旋转柱体，作为融合树（樱花式弯曲分叉主干 + 金合欢式平顶伞冠）的树干。
    public static final RegistryObject<Block> CAIN_LOG = BLOCKS.register("cain_log",
        () -> new RotatedPillarBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("cain_log"))
            .mapColor(MapColor.COLOR_RED)
            .strength(2.0F)
            .sound(SoundType.WOOD)
        )
    );
    public static final RegistryObject<Item> CAIN_LOG_ITEM = ITEMS.register("cain_log",
        () -> new BlockItem(CAIN_LOG.get(), new Item.Properties().setId(ITEMS.key("cain_log")))
    );

    // 该隐木板：橡木板纹理改暗红与米白逐条相间，1 原木合成 4 木板，可作为建筑材料使用
    public static final RegistryObject<Block> CAIN_PLANKS = BLOCKS.register("cain_planks",
        () -> new Block(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("cain_planks"))
            .mapColor(MapColor.COLOR_RED)
            .strength(2.0F, 3.0F)
            .sound(SoundType.WOOD)
        )
    );
    public static final RegistryObject<Item> CAIN_PLANKS_ITEM = ITEMS.register("cain_planks",
        () -> new BlockItem(CAIN_PLANKS.get(), new Item.Properties().setId(ITEMS.key("cain_planks")))
    );

    // 该隐树叶：原版深色橡木树叶改暗红与灰相间；Untinted 不随群系染色，保留自绘配色，
    // 掉落暗红落叶粒子。可剪切、可自然衰减（LeavesBlock 机制）。
    public static final RegistryObject<Block> CAIN_LEAVES = BLOCKS.register("cain_leaves",
        () -> new UntintedParticleLeavesBlock(0.05F,
            ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0x8A2A28),
            BlockBehaviour.Properties.of()
                .setId(BLOCKS.key("cain_leaves"))
                .mapColor(MapColor.COLOR_RED)
                .strength(0.2F)
                .sound(SoundType.GRASS)
                .noOcclusion()
                .randomTicks()
        )
    );
    public static final RegistryObject<Item> CAIN_LEAVES_ITEM = ITEMS.register("cain_leaves",
        () -> new BlockItem(CAIN_LEAVES.get(), new Item.Properties().setId(ITEMS.key("cain_leaves")))
    );

    // 该隐树苗：指向 cain_tree 配置特征（融合樱花主干 + 金合欢树冠）
    public static final TreeGrower CAIN_TREE_GROWER = new TreeGrower(
        "cain", Optional.empty(),
        Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, id("cain_tree"))),
        Optional.empty()
    );
    public static final RegistryObject<Block> CAIN_SAPLING = BLOCKS.register("cain_sapling",
        () -> new SaplingBlock(CAIN_TREE_GROWER, BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("cain_sapling"))
            .mapColor(MapColor.COLOR_RED)
            .noCollision()
            .strength(0.0F)
            .sound(SoundType.GRASS)
            .randomTicks()
        )
    );
    public static final RegistryObject<Item> CAIN_SAPLING_ITEM = ITEMS.register("cain_sapling",
        () -> new BlockItem(CAIN_SAPLING.get(), new Item.Properties().setId(ITEMS.key("cain_sapling")))
    );

    // 研钵：工具定位。主手持银丝右键，消耗 1 银丝掉落 3 银粉（参考堆肥桶）。
    // 合成：上排居中 1 木棍，中排两端 + 下排整排紫水晶（原版工作台）。
    public static final RegistryObject<Block> MORTAR = BLOCKS.register("mortar",
        () -> new MortarBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("mortar"))
            .mapColor(MapColor.COLOR_PURPLE)
            .strength(1.5F, 6.0F)
            .sound(SoundType.STONE)
        )
    );
    public static final RegistryObject<Item> MORTAR_ITEM = ITEMS.register("mortar",
        () -> new BlockItem(MORTAR.get(), new Item.Properties().setId(ITEMS.key("mortar")))
    );

    // ==================== 银工具五件套 ====================
    // 伤害参数 = 最终伤害 - 2（玩家基础1 + 银材料bonus1）；攻速参数 = 最终攻速 - 4
    public static final RegistryObject<Item> SILVER_SWORD = ITEMS.register("silver_sword",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_sword"))
            .sword(SILVER_TOOL_MATERIAL, 3.0F, -2.4F))  // 最终伤害5，攻速1.6
    );
    public static final RegistryObject<Item> SILVER_AXE = ITEMS.register("silver_axe",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_axe"))
            .axe(SILVER_TOOL_MATERIAL, 5.5F, -2.0F))   // 最终伤害7.5，攻速2.0，自动破盾
    );
    public static final RegistryObject<Item> SILVER_PICKAXE = ITEMS.register("silver_pickaxe",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_pickaxe"))
            .pickaxe(SILVER_TOOL_MATERIAL, 0.0F, -2.8F)) // 最终伤害2，石级挖掘
    );
    public static final RegistryObject<Item> SILVER_SHOVEL = ITEMS.register("silver_shovel",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_shovel"))
            .shovel(SILVER_TOOL_MATERIAL, 1.5F, -3.0F))  // 最终伤害3.5
    );
    public static final RegistryObject<Item> SILVER_HOE = ITEMS.register("silver_hoe",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_hoe"))
            .hoe(SILVER_TOOL_MATERIAL, -1.0F, -3.0F))    // 最终伤害1
    );
    // 银矛：伤害3.5（材料bonus2.5+玩家基础1）、攻速1.10（参数=1/1.10）、附魔18
    // 其余冲锋/突刺参数照搬原版铁矛，用法一致
    public static final RegistryObject<Item> SILVER_SPEAR = ITEMS.register("silver_spear",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_spear"))
            .spear(
                SILVER_SPEAR_MATERIAL,
                1.0F / 1.10F,  // 攻速 1.10（原版铁矛 0.95 → 攻速1.05）
                0.95F, 0.6F, 2.5F, 8.0F, 6.75F, 5.1F, 11.25F, 4.6F  // 其余照搬铁矛
            ))
    );

    // ==================== 银盔甲四件套 ====================
    // humanoidArmor 会按 material.durability×部位系数算耐久，随后用 durability() 覆写为指定值
    public static final RegistryObject<Item> SILVER_HELMET = ITEMS.register("silver_helmet",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_helmet"))
            .humanoidArmor(SILVER_ARMOR_MATERIAL, ArmorType.HELMET).durability(120))
    );
    public static final RegistryObject<Item> SILVER_CHESTPLATE = ITEMS.register("silver_chestplate",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_chestplate"))
            .humanoidArmor(SILVER_ARMOR_MATERIAL, ArmorType.CHESTPLATE).durability(200))
    );
    public static final RegistryObject<Item> SILVER_LEGGINGS = ITEMS.register("silver_leggings",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_leggings"))
            .humanoidArmor(SILVER_ARMOR_MATERIAL, ArmorType.LEGGINGS).durability(182))
    );
    public static final RegistryObject<Item> SILVER_BOOTS = ITEMS.register("silver_boots",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_boots"))
            .humanoidArmor(SILVER_ARMOR_MATERIAL, ArmorType.BOOTS).durability(135))
    );

    // ==================== 银系材料与方块 ====================
    // 银锭、粗银：属性照搬原版金锭/粗金（可堆叠64），仅换贴图
    public static final RegistryObject<Item> SILVER_INGOT = ITEMS.register("silver_ingot",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_ingot")))
    );
    public static final RegistryObject<Item> RAW_SILVER = ITEMS.register("raw_silver",
        () -> new Item(new Item.Properties().setId(ITEMS.key("raw_silver")))
    );

    // 银十字架：与高级吸血鬼缔结契约的信物（手持右键交易）。
    // 配方为合成表十字摆 5 银锭；Tool 数据组件标记为工具，银锭耐久 160 / 附魔 18 / 可银锭修复。
    // 模型仍在制作中，当前用 16×16 占位十字贴图，后续直接替换 textures/item/silver_cross.png 即可。
    public static final RegistryObject<Item> SILVER_CROSS = ITEMS.register("silver_cross",
        () -> new Item(new Item.Properties()
            .setId(ITEMS.key("silver_cross"))
            .component(DataComponents.TOOL, new Tool(List.of(), 1.0F, 0, true))
            .durability(160)
            .enchantable(18)
            .repairable(SILVER_TOOL_MATERIALS))
    );

    // 银矿石：照搬金矿（硬度3.0/3.0、石头声、需铁级工具、0经验），掉落由 loot table 控制
    public static final RegistryObject<Block> SILVER_ORE = BLOCKS.register("silver_ore",
        () -> new DropExperienceBlock(ConstantInt.of(0), BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("silver_ore"))
            .mapColor(MapColor.STONE)
            .requiresCorrectToolForDrops()
            .strength(3.0F, 3.0F)
        )
    );
    // 深层银矿石：照搬深层金矿（硬度4.5/3.0、深板岩声）
    public static final RegistryObject<Block> DEEPSLATE_SILVER_ORE = BLOCKS.register("deepslate_silver_ore",
        () -> new DropExperienceBlock(ConstantInt.of(0), BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("deepslate_silver_ore"))
            .mapColor(MapColor.DEEPSLATE)
            .requiresCorrectToolForDrops()
            .strength(4.5F, 3.0F)
            .sound(SoundType.DEEPSLATE)
        )
    );
    // 银块：照搬金块（硬度3.0/6.0、金属声、需铁级工具）
    public static final RegistryObject<Block> SILVER_BLOCK = BLOCKS.register("silver_block",
        () -> new Block(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("silver_block"))
            .mapColor(MapColor.METAL)
            .requiresCorrectToolForDrops()
            .strength(3.0F, 6.0F)
            .sound(SoundType.METAL)
        )
    );

    // 对应的方块物品
    public static final RegistryObject<Item> SILVER_ORE_ITEM = ITEMS.register("silver_ore",
        () -> new BlockItem(SILVER_ORE.get(), new Item.Properties().setId(ITEMS.key("silver_ore")))
    );
    public static final RegistryObject<Item> DEEPSLATE_SILVER_ORE_ITEM = ITEMS.register("deepslate_silver_ore",
        () -> new BlockItem(DEEPSLATE_SILVER_ORE.get(), new Item.Properties().setId(ITEMS.key("deepslate_silver_ore")))
    );
    public static final RegistryObject<Item> SILVER_BLOCK_ITEM = ITEMS.register("silver_block",
        () -> new BlockItem(SILVER_BLOCK.get(), new Item.Properties().setId(ITEMS.key("silver_block")))
    );

    // ==================== 银发电机（红石器）====================
    // 贴高炉放置，读燃料槽按时长输出递减红石信号。橙红面(FACING)贴高炉，扁形口输出。
    public static final RegistryObject<Block> SILVER_GENERATOR = BLOCKS.register("silver_generator",
        () -> new SilverGeneratorBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("silver_generator"))
            .mapColor(MapColor.METAL)
            .strength(3.0F, 6.0F)
            .sound(SoundType.METAL)
            .requiresCorrectToolForDrops()
        )
    );
    public static final RegistryObject<Item> SILVER_GENERATOR_ITEM = ITEMS.register("silver_generator",
        () -> new BlockItem(SILVER_GENERATOR.get(), new Item.Properties().setId(ITEMS.key("silver_generator")))
    );
    public static final RegistryObject<BlockEntityType<SilverGeneratorBlockEntity>> SILVER_GENERATOR_BE_TYPE =
        BLOCK_ENTITY_TYPES.register("silver_generator",
            () -> new BlockEntityType<>(SilverGeneratorBlockEntity::new, Set.of(SILVER_GENERATOR.get()))
        );

    // ==================== 红石阻断器（红石器）====================
    // 放下即生效：以自身为中心各轴 ±2 格（5×5×5）内所有红石信号归零，回路无法闭合。
    // 拦截逻辑在 RedstoneBlockerMixin 中，本方块仅作为范围查询的标记。
    public static final RegistryObject<Block> REDSTONE_BLOCKER = BLOCKS.register("redstone_blocker",
        () -> new RedstoneBlockerBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("redstone_blocker"))
            .mapColor(MapColor.METAL)
            .strength(3.0F, 6.0F)
            .sound(SoundType.METAL)
            .requiresCorrectToolForDrops()
        )
    );
    public static final RegistryObject<Item> REDSTONE_BLOCKER_ITEM = ITEMS.register("redstone_blocker",
        () -> new BlockItem(REDSTONE_BLOCKER.get(), new Item.Properties().setId(ITEMS.key("redstone_blocker")))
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

    // ==================== 下级吸血鬼（被银套装克制的特殊生物）====================
    public static final RegistryObject<EntityType<LowerVampireEntity>> LOWER_VAMPIRE =
        ENTITY_TYPES.register("lower_vampire",
            () -> EntityType.Builder.<LowerVampireEntity>of(LowerVampireEntity::new, MobCategory.MONSTER)
                .sized(0.6F, 1.95F)   // 人形尺寸，与僵尸一致
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("lower_vampire")))
        );
    // 刷怪蛋：1.21 通过 ENTITY_DATA 组件绑定实体类型
    public static final RegistryObject<Item> LOWER_VAMPIRE_SPAWN_EGG = ITEMS.register("lower_vampire_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("lower_vampire_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(LOWER_VAMPIRE.get(), new CompoundTag())))
    );

    // ==================== 高级吸血鬼及其召唤物 ====================
    public static final RegistryObject<EntityType<AdvancedVampireEntity>> ADVANCED_VAMPIRE =
        ENTITY_TYPES.register("advanced_vampire",
            () -> EntityType.Builder.<AdvancedVampireEntity>of(AdvancedVampireEntity::new, MobCategory.MONSTER)
                .sized(0.6F, 1.95F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("advanced_vampire")))
        );
    public static final RegistryObject<Item> ADVANCED_VAMPIRE_SPAWN_EGG = ITEMS.register("advanced_vampire_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("advanced_vampire_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(ADVANCED_VAMPIRE.get(), new CompoundTag())))
    );

    /** 喋血蝙蝠：高级吸血鬼第二式召唤，带无限喋血效果 */
    public static final RegistryObject<EntityType<BloodthirstyBatEntity>> BLOODTHIRSTY_BAT =
        ENTITY_TYPES.register("bloodthirsty_bat",
            () -> EntityType.Builder.<BloodthirstyBatEntity>of(BloodthirstyBatEntity::new, MobCategory.MONSTER)
                .sized(0.5F, 0.9F)   // 与原版蝙蝠一致
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("bloodthirsty_bat")))
        );

    /** 魔法球：黑色雪球弹射物（第三式），外观用 MAGIC_ORB 物品 */
    public static final RegistryObject<Item> MAGIC_ORB = ITEMS.register("magic_orb",
        () -> new Item(new Item.Properties().setId(ITEMS.key("magic_orb")))
    );
    public static final RegistryObject<EntityType<MagicOrbEntity>> MAGIC_ORB_ENTITY =
        ENTITY_TYPES.register("magic_orb_entity",
            () -> EntityType.Builder.<MagicOrbEntity>of(MagicOrbEntity::new, MobCategory.MISC)
                .sized(0.25F, 0.25F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("magic_orb_entity")))
        );

    /** 血色地刺：高级吸血鬼第四式，复刻唤魔者尖牙，红色滴水石锥贴图 */
    public static final RegistryObject<EntityType<BloodSpikeEntity>> BLOOD_SPIKE =
        ENTITY_TYPES.register("blood_spike",
            () -> EntityType.Builder.<BloodSpikeEntity>of(BloodSpikeEntity::new, MobCategory.MISC)
                .sized(0.5F, 0.5F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("blood_spike")))
        );

    // ==================== 石像鬼（独立建模，幻翼式飞行，白天石化）====================
    public static final RegistryObject<EntityType<GargoyleEntity>> GARGOYLE =
        ENTITY_TYPES.register("gargoyle",
            () -> EntityType.Builder.<GargoyleEntity>of(GargoyleEntity::new, MobCategory.MONSTER)
                .sized(1.8F, 3.0F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("gargoyle")))
        );
    public static final RegistryObject<Item> GARGOYLE_SPAWN_EGG = ITEMS.register("gargoyle_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("gargoyle_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(GARGOYLE.get(), new CompoundTag())))
    );

    // ==================== 狼人（4~6 只成群，双攻击方式）====================
    public static final RegistryObject<EntityType<WerewolfEntity>> WEREWOLF =
        ENTITY_TYPES.register("werewolf",
            () -> EntityType.Builder.<WerewolfEntity>of(WerewolfEntity::new, MobCategory.MONSTER)
                .sized(0.7F, 2.0F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("werewolf")))
        );
    public static final RegistryObject<Item> WEREWOLF_SPAWN_EGG = ITEMS.register("werewolf_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("werewolf_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(WEREWOLF.get(), new CompoundTag())))
    );

    /** 石化石像鬼方块：仅保留注册以兼容早期存档残留方块，新生成的石像鬼白天不再放置（脚底直接贴地） */
    public static final RegistryObject<Block> PETRIFIED_GARGOYLE = BLOCKS.register("petrified_gargoyle",
        () -> new PetrifiedGargoyleBlock(BlockBehaviour.Properties.of()
            .strength(2.0F)
            .sound(SoundType.STONE)
            .mapColor(MapColor.STONE)
            .setId(BLOCKS.key("petrified_gargoyle")))
    );
    public static final RegistryObject<BlockEntityType<PetrifiedGargoyleBlockEntity>> PETRIFIED_GARGOYLE_BE =
        BLOCK_ENTITY_TYPES.register("petrified_gargoyle",
            () -> new BlockEntityType<>(PetrifiedGargoyleBlockEntity::new, Set.of(PETRIFIED_GARGOYLE.get()))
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
                output.accept(CAIN_SOIL_ITEM.get());
                output.accept(CAIN_LOG_ITEM.get());
                output.accept(CAIN_PLANKS_ITEM.get());
                output.accept(CAIN_LEAVES_ITEM.get());
                output.accept(CAIN_SAPLING_ITEM.get());
                output.accept(RAW_SILVER.get());
                output.accept(SILVER_INGOT.get());
                output.accept(SILVER_ORE_ITEM.get());
                output.accept(DEEPSLATE_SILVER_ORE_ITEM.get());
                output.accept(SILVER_BLOCK_ITEM.get());
                output.accept(SILVER_GENERATOR_ITEM.get());
                output.accept(REDSTONE_BLOCKER_ITEM.get());
                output.accept(REVERIE_TERMINAL_ITEM.get());
                output.accept(MORTAR_ITEM.get());
                output.accept(LOWER_VAMPIRE_SPAWN_EGG.get());
                output.accept(ADVANCED_VAMPIRE_SPAWN_EGG.get());
                output.accept(GARGOYLE_SPAWN_EGG.get());
                output.accept(WEREWOLF_SPAWN_EGG.get());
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
                output.accept(SILVER_WIRE.get());
                output.accept(SILVER_POWDER.get());
                output.accept(MORTAR_ITEM.get());
                output.accept(SILVER_SWORD.get());
                output.accept(SILVER_AXE.get());
                output.accept(SILVER_PICKAXE.get());
                output.accept(SILVER_SHOVEL.get());
                output.accept(SILVER_HOE.get());
                output.accept(SILVER_SPEAR.get());
                output.accept(SILVER_CROSS.get());
                output.accept(SILVER_HELMET.get());
                output.accept(SILVER_CHESTPLATE.get());
                output.accept(SILVER_LEGGINGS.get());
                output.accept(SILVER_BOOTS.get());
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
        // Register block entities
        BLOCK_ENTITY_TYPES.register(modBusGroup);
        // 生物实体与状态效果
        ENTITY_TYPES.register(modBusGroup);
        VampireEffects.MOB_EFFECTS.register(modBusGroup);
        // 数据组件（银特质）
        DATA_COMPONENTS.register(modBusGroup);

        // 下级吸血鬼：属性、生成规则、伤害事件
        EntityAttributeCreationEvent.BUS.addListener(EndReverie::onEntityAttributes);
        SpawnPlacementRegisterEvent.BUS.addListener(EndReverie::onSpawnPlacement);
        LivingDamageEvent.BUS.addListener(VampireEvents::onLivingDamage);
        LivingHurtEvent.BUS.addListener(VampireEvents::onLivingHurt);
        LivingHurtEvent.BUS.addListener(VampireTradeEvents::onLivingHurt);
        LivingDeathEvent.BUS.addListener(VampireTradeEvents::onPlayerDeath);
        // 银粉临时附魔：副手银粉 + 主手原版工具/盔甲右键
        PlayerInteractEvent.RightClickItem.BUS.addListener(SilverPowderEnchantEvent::onRightClickItem);
        // 银十字架与高级吸血鬼交易 / 友方输血与治疗
        PlayerInteractEvent.EntityInteract.BUS.addListener(VampireTradeEvents::onEntityInteract);
        // 聊天栏 /stop @ <高级吸血鬼名> <玩家名>：标记友方单位
        CommandEvent.BUS.addListener((java.util.function.Predicate<CommandEvent>) VampireStopCommand::onCommand);
        // 客户端：模型层与渲染器
        EntityRenderersEvent.RegisterLayerDefinitions.BUS.addListener(EndReverie::onRegisterLayers);
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(EndReverie::onRegisterRenderers);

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

    /** 注册吸血鬼系、召唤物、石像鬼与狼人属性 */
    private static void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(LOWER_VAMPIRE.get(), LowerVampireEntity.createAttributes().build());
        event.put(ADVANCED_VAMPIRE.get(), AdvancedVampireEntity.createAttributes().build());
        event.put(BLOODTHIRSTY_BAT.get(), BloodthirstyBatEntity.createAttributes().build());
        event.put(GARGOYLE.get(), GargoyleEntity.createAttributes().build());
        event.put(WEREWOLF.get(), WerewolfEntity.createAttributes().build());
    }

    /** 注册生成规则：与主世界怪物一样在地面生成，需黑暗处 */
    private static void onSpawnPlacement(SpawnPlacementRegisterEvent event) {
        event.register(LOWER_VAMPIRE.get(), SpawnPlacementTypes.ON_GROUND,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type, level, reason, pos, random) ->
                net.minecraft.world.entity.monster.Monster.checkMonsterSpawnRules(type, level, reason, pos, random),
            SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(ADVANCED_VAMPIRE.get(), SpawnPlacementTypes.ON_GROUND,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type, level, reason, pos, random) ->
                net.minecraft.world.entity.monster.Monster.checkMonsterSpawnRules(type, level, reason, pos, random),
            SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(GARGOYLE.get(), SpawnPlacementTypes.ON_GROUND,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type, level, reason, pos, random) ->
                net.minecraft.world.entity.monster.Monster.checkMonsterSpawnRules(type, level, reason, pos, random),
            SpawnPlacementRegisterEvent.Operation.REPLACE);
        event.register(WEREWOLF.get(), SpawnPlacementTypes.ON_GROUND,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type, level, reason, pos, random) ->
                net.minecraft.world.entity.monster.Monster.checkMonsterSpawnRules(type, level, reason, pos, random),
            SpawnPlacementRegisterEvent.Operation.REPLACE);
    }

    /** 注册模型层（客户端） */
    private static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LowerVampireRenderer.LAYER_LOCATION, LowerVampireRenderer::createBodyLayer);
        event.registerLayerDefinition(AdvancedVampireRenderer.LAYER_LOCATION, AdvancedVampireRenderer::createBodyLayer);
        event.registerLayerDefinition(VampireAccessoriesModel.CAPE_LAYER, VampireAccessoriesModel.Cape::createLayer);
        event.registerLayerDefinition(VampireAccessoriesModel.STAFF_LAYER, VampireAccessoriesModel.Staff::createLayer);
        event.registerLayerDefinition(GargoyleModel.LAYER_LOCATION, GargoyleModel::createBodyLayer);
        event.registerLayerDefinition(WerewolfModel.LAYER_LOCATION, WerewolfModel::createBodyLayer);
    }

    /** 注册实体渲染器（客户端） */
    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LOWER_VAMPIRE.get(), LowerVampireRenderer::new);
        event.registerEntityRenderer(ADVANCED_VAMPIRE.get(), AdvancedVampireRenderer::new);
        event.registerEntityRenderer(BLOODTHIRSTY_BAT.get(),
            net.minecraft.client.renderer.entity.BatRenderer::new);
        event.registerEntityRenderer(MAGIC_ORB_ENTITY.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        event.registerEntityRenderer(BLOOD_SPIKE.get(), BloodSpikeRenderer::new);
        event.registerEntityRenderer(GARGOYLE.get(), GargoyleRenderer::new);
        event.registerEntityRenderer(WEREWOLF.get(), WerewolfRenderer::new);
        // 石化石像方块 RenderShape.INVISIBLE，外观由常驻的 GargoyleEntity 渲染器绘制（灰石贴图）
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

            event.enqueueWork(() -> {
                // 绑定新末终端的 GUI
                net.minecraft.client.gui.screens.MenuScreens.register(
                    io.github.dasylound.end_reverie.terminal.EndReverieTerminalRegisters.REVERIE_TERMINAL_MENU.get(),
                    io.github.dasylound.end_reverie.terminal.ReverieTerminalScreen::new);

                // 银粉用 cutout 渲染层：透明区域被裁剪，呈现红石粉那样的中心点状粉末，
                // 而不是 solid 层下一整块实心的"地毯"。
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                    SILVER_POWDER_BLOCK.get(),
                    net.minecraft.client.renderer.chunk.ChunkSectionLayer.CUTOUT);
            });

            // 手持银特质物品的蓝白光晕粒子
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                SilverGlintParticles::onClientPostTick);
        }
    }
}
