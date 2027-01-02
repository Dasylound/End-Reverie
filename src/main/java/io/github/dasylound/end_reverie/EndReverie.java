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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.SwingAnimation;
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
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.EitherHolder;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.UntintedParticleLeavesBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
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

    public static void logInfo(String message) {
        LOGGER.info(message);
    }
    // Create a Deferred Register to hold Blocks which will all be registered under the "end_reverie" namespace
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    // Create a Deferred Register to hold Items which will all be registered under the "end_reverie" namespace
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    // Create a Deferred Register to hold CreativeModeTabs which will all be registered under the "end_reverie" namespace
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    // 方块实体注册器
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    // 流体与流体类型注册器
    public static final DeferredRegister<net.minecraft.world.level.material.Fluid> FLUIDS =
        DeferredRegister.create(Registries.FLUID, MODID);
    public static final DeferredRegister<net.minecraftforge.fluids.FluidType> FLUID_TYPES =
        DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, MODID);
    // 世界特征注册器
    public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
        DeferredRegister.create(Registries.FEATURE, MODID);
    public static final RegistryObject<EndFungusFeature> CRIMSON_FUNGUS_PATCH =
        FEATURES.register("crimson_fungus_patch", EndFungusFeature::new);
    public static final RegistryObject<BlackwoodTreeFeature> BLACKWOOD_TREE =
        FEATURES.register("blackwood_tree", BlackwoodTreeFeature::new);
    public static final RegistryObject<NetherIronOreFeature> NETHER_IRON_ORE_FEATURE =
        FEATURES.register("nether_iron_ore", NetherIronOreFeature::new);
    // 音效注册器
    public static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUND_EVENTS =
        DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> BLACKWOOD_DRUM =
        SOUND_EVENTS.register("block.blackwood_drum",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id("block.blackwood_drum")));
    // 末地城加建结构片段
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> STRUCTURE_PIECE_TYPES =
        DeferredRegister.create(Registries.STRUCTURE_PIECE, MODID);
    public static final RegistryObject<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> END_CITY_EXPANSION =
        STRUCTURE_PIECE_TYPES.register("end_city_expansion", () -> EndCityExpansionPiece::new);
    // 末地庄园结构片段
    public static final RegistryObject<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> END_MANOR_PIECE =
        STRUCTURE_PIECE_TYPES.register("end_manor_piece", () -> EndManorPiece::new);
    // 末地庄园灯塔检索结构的占位片段（不放置方块）
    public static final RegistryObject<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> END_MANOR_LIGHTHOUSE_PIECE =
        STRUCTURE_PIECE_TYPES.register("end_manor_lighthouse_piece", () -> EndManorLighthousePiece::new);
    // 菜单类型注册器
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENU_TYPES =
        DeferredRegister.create(Registries.MENU, MODID);
    // 生物实体注册器
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    // 怪力药水相关的状态效果与药水注册器
    public static final DeferredRegister<net.minecraft.world.effect.MobEffect> EFFECTS =
        DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    public static final DeferredRegister<net.minecraft.world.item.alchemy.Potion> POTIONS =
        DeferredRegister.create(Registries.POTION, MODID);
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> MIGHTY_GRIP =
        EFFECTS.register("mighty_grip", MightyGripEffect::new);
    public static final RegistryObject<net.minecraft.world.item.alchemy.Potion> MIGHTY_POTION =
        POTIONS.register("mighty_potion", () -> new net.minecraft.world.item.alchemy.Potion(
            "end_reverie.mighty_potion",
            new net.minecraft.world.effect.MobEffectInstance(
                MIGHTY_GRIP.getHolder().orElseThrow(),
                net.minecraft.world.effect.MobEffectInstance.INFINITE_DURATION,
                0, false, false, true)
        ));
    // 海洋药水相关的状态效果与药水：永久水肺 + 海洋生物和平 + 空手巨浪
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> OCEAN_ATTUNEMENT =
        EFFECTS.register("ocean_attunement", OceanAttunementEffect::new);
    public static final RegistryObject<net.minecraft.world.item.alchemy.Potion> OCEAN_POTION =
        POTIONS.register("ocean_potion", () -> new net.minecraft.world.item.alchemy.Potion(
            "end_reverie.ocean_potion",
            new net.minecraft.world.effect.MobEffectInstance(
                OCEAN_ATTUNEMENT.getHolder().orElseThrow(),
                net.minecraft.world.effect.MobEffectInstance.INFINITE_DURATION,
                0, false, false, true)
        ));
    // 根源药水相关的状态效果与药水：喝下后进入 60 秒旁观者模式，结束后恢复原模式与坐标
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> ROOT_SPECTATE =
        EFFECTS.register("root_spectate", RootSpectateEffect::new);
    // 渊海重弓：流血（每秒 2 点生命，10 秒）与渊海滞流（-80% 移速，5 秒）
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> BLEEDING =
        EFFECTS.register("bleeding", BleedingEffect::new);
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> ABYSSAL_SLOW =
        EFFECTS.register("abyssal_slow", AbyssalSlowEffect::new);
    // 末影手里剑：重力（1 秒 1 级，持续向下拽）
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> GRAVITY =
        EFFECTS.register("gravity", GravityEffect::new);
    // 孪生恐惧：龙息阴燃（3 秒 4 点魔法/秒，水牛奶不可清除，减伤 30%）
    // 与龙息侵蚀（范围内移速 -50%、护甲/免伤 -20%）
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> DRAGON_BREATH_SMOLDER =
        EFFECTS.register("dragon_breath_smolder", DragonBreathSmolderEffect::new);
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> DRAGON_BREATH_FIELD =
        EFFECTS.register("dragon_breath_field", DragonBreathFieldEffect::new);
    // 龙族伤害（云载瞬间效果）：由原版龙息云每 20 tick 原生结算专属龙族伤害
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> DRAGON_BREATH_DAMAGE =
        EFFECTS.register("dragon_breath_damage", DragonBreathDamageEffect::new);
    // 脆化：每级使受到的伤害增加 2（护甲之后结算），可被抗性提升减伤；末影龙 p1 龙威随机施加
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> BRITTLE =
        EFFECTS.register("brittle", BrittleEffect::new);
    // 龙炎·终末赭霆裁世：龙刃和鸣（2 秒禁操作 + 护甲 -10%）、终末龙息灼烧（3 秒 3 点/秒）
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> FINAL_BLADE_RESONANCE =
        EFFECTS.register("final_blade_resonance", FinalBladeResonanceEffect::new);
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> FINAL_BLADE_BURN =
        EFFECTS.register("final_blade_burn", FinalBladeBurnEffect::new);
    public static final RegistryObject<net.minecraft.world.item.alchemy.Potion> ROOT_POTION =
        POTIONS.register("root_potion", () -> new net.minecraft.world.item.alchemy.Potion(
            "end_reverie.root_potion",
            new net.minecraft.world.effect.MobEffectInstance(
                ROOT_SPECTATE.getHolder().orElseThrow(),
                1200, 0, false, false, true)
        ));
    // 寒冷：冰雪女皇暴风雪 / 玩家冰原皇冠暴风雪施加的负面效果（持续冻结，30 秒）
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> COLD =
        EFFECTS.register("cold", ColdEffect::new);
    // 数据组件注册器（银特质：临时附魔状态）
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
        DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);
    public static final RegistryObject<DataComponentType<Long>> SILVER_TRAIT =
        DATA_COMPONENTS.register("silver_trait", () -> SilverTrait.TYPE);
    // 炼狱厨子专用配方类型与序列化器：与原版熔炼 JSON 格式相同，但只有厨子能识别
    // 必须通过 Forge DeferredRegister 注册，静态直接 Registry.register 会遇到已锁定的注册表
    public static final net.minecraftforge.registries.DeferredRegister<net.minecraft.world.item.crafting.RecipeType<?>> INFERNAL_CHEF_RECIPE_TYPES =
        net.minecraftforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.RECIPE_TYPE, MODID);
    public static final net.minecraftforge.registries.DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> INFERNAL_CHEF_RECIPE_SERIALIZERS =
        net.minecraftforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.RECIPE_SERIALIZER, MODID);

    /** 黑碧玺矿放置过滤：仅在周围有大片花岗岩处生成。 */
    public static final net.minecraftforge.registries.DeferredRegister<
        net.minecraft.world.level.levelgen.placement.PlacementModifierType<?>> PLACEMENT_MODIFIER_TYPES =
        net.minecraftforge.registries.DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, MODID);
    public static final RegistryObject<net.minecraft.world.level.levelgen.placement.PlacementModifierType<GraniteAreaFilter>> GRANITE_AREA_FILTER =
        PLACEMENT_MODIFIER_TYPES.register("granite_area", () ->
            new net.minecraft.world.level.levelgen.placement.PlacementModifierType<GraniteAreaFilter>() {
                @Override
                public com.mojang.serialization.MapCodec<GraniteAreaFilter> codec() {
                    return com.mojang.serialization.MapCodec.unit(GraniteAreaFilter.INSTANCE);
                }
            });
    @SuppressWarnings("unchecked")
    public static final net.minecraftforge.registries.RegistryObject<net.minecraft.world.item.crafting.RecipeType<net.minecraft.world.item.crafting.SmeltingRecipe>> INFERNAL_CHEF_SMELTING =
        INFERNAL_CHEF_RECIPE_TYPES.register("infernal_chef_smelting", () ->
            (net.minecraft.world.item.crafting.RecipeType<net.minecraft.world.item.crafting.SmeltingRecipe>)
                (net.minecraft.world.item.crafting.RecipeType<?>) net.minecraft.world.item.crafting.RecipeType.simple(id("infernal_chef_smelting")));
    public static final net.minecraftforge.registries.RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<net.minecraft.world.item.crafting.SmeltingRecipe>> INFERNAL_CHEF_SMELTING_SERIALIZER =
        INFERNAL_CHEF_RECIPE_SERIALIZERS.register("infernal_chef_smelting", () ->
            new net.minecraft.world.item.crafting.AbstractCookingRecipe.Serializer<>(
                InfernalChefSmeltingRecipe::new, 200));
    // 末狱亘古之炉专用烧炼配方：只在亘古之炉生效，原版熔炉读不到
    @SuppressWarnings("unchecked")
    public static final net.minecraftforge.registries.RegistryObject<net.minecraft.world.item.crafting.RecipeType<net.minecraft.world.item.crafting.SmeltingRecipe>> ANCIENT_FURNACE_SMELTING =
        INFERNAL_CHEF_RECIPE_TYPES.register("ancient_furnace_smelting", () ->
            (net.minecraft.world.item.crafting.RecipeType<net.minecraft.world.item.crafting.SmeltingRecipe>)
                (net.minecraft.world.item.crafting.RecipeType<?>) net.minecraft.world.item.crafting.RecipeType.simple(id("ancient_furnace_smelting")));
    public static final net.minecraftforge.registries.RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<net.minecraft.world.item.crafting.SmeltingRecipe>> ANCIENT_FURNACE_SMELTING_SERIALIZER =
        INFERNAL_CHEF_RECIPE_SERIALIZERS.register("ancient_furnace_smelting", () ->
            new net.minecraft.world.item.crafting.AbstractCookingRecipe.Serializer<>(
                AncientNetherFurnaceSmeltingRecipe::new, 200));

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

    // 罚斫斧：金斧 + 下界合金升级模板 + 下界合金锭 锻造而来
    // 14 攻击伤害（1 + 13），攻速沿用金斧（4 - 3 = 1），低耐久 32
    public static final RegistryObject<Item> PUNISHING_AXE = ITEMS.register("punishing_axe",
        () -> new Item(new Item.Properties()
            .setId(ITEMS.key("punishing_axe"))
            .axe(ToolMaterial.GOLD, 13.0F, -3.0F)
            .durability(32)
        )
    );

    // crystal 材质：耐久 250、附魔值 20、无修理材料（空标签 = 无法修理）
    // 挖掘标签也用空标签（剑用不到）
    public static final ToolMaterial CRYSTAL = new ToolMaterial(
        TagKey.create(Registries.BLOCK, id("none")),
        250,       // 耐久
        6.0F,      // 挖掘速度（剑用不到）
        2.0F,      // 攻击伤害加成（被匕首的 attributes 覆盖，不生效）
        20,        // 附魔值（高于钻石 10，接近金 22）
        TagKey.create(Registries.ITEM, id("none")) // 修理材料空标签 = 无法修理
    );

    // 鞣弱水御晶胞：短剑/匕首，爆炸类伤害，攻速快、距离短、手持加速
    // 总伤害 7（基础 2 + 5），攻速 2.0（基础 4.0 - 2.0），攻击距离 2.0（基础 3.0 - 1.0）
    // 移速 +0.02、游泳速度 +0.8
    // 攻击伤害/攻速用官方 base_attack_* ID，提示框才会显示为“武器”而不是“装备”
    public static final RegistryObject<Item> FRAIL_CRYSTAL_GRASP = ITEMS.register("frail_crystal_grasp",
        () -> new io.github.dasylound.end_reverie.item.FrailCrystalGraspItem(new Item.Properties()
            .setId(ITEMS.key("frail_crystal_grasp"))
            // sword 提供武器标记与攻速基准；attributes 会覆盖其默认属性，所以下面把属性写齐
            .sword(CRYSTAL, 6.0F, -2.0F)
            // 攻击使用戳刺（STAB）动画，时长 6 tick 与原版默认一致
            .component(net.minecraft.core.component.DataComponents.SWING_ANIMATION,
                new net.minecraft.world.item.component.SwingAnimation(
                    net.minecraft.world.item.SwingAnimationType.STAB, 6))
            .attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 5.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE,
                    new AttributeModifier(id("grasp_attack_range"), -1.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(id("grasp_movement_speed"), 0.02, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(ForgeMod.SWIM_SPEED.getHolder().get(),
                    new AttributeModifier(id("grasp_swim_speed"), 0.8, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .build())
        )
    );

    // 淬炼水枪晶段：手持 6 攻击 / 1 攻速 / -0.5 距离 / +0.05 移速 / +0.8 游泳速度，
    // 普通攻击走原版爆炸伤害，暴击触发无友伤且不破方块的末影水晶爆炸；耐久沿用 CRYSTAL（250，不额外提升）
    public static final RegistryObject<Item> TEMPERED_CRYSTAL = ITEMS.register("tempered_crystal_segment",
        () -> new io.github.dasylound.end_reverie.item.TemperedCrystalItem(new Item.Properties()
            .setId(ITEMS.key("tempered_crystal_segment"))
            .sword(CRYSTAL, 6.0F, -2.0F)
            .component(net.minecraft.core.component.DataComponents.SWING_ANIMATION,
                new net.minecraft.world.item.component.SwingAnimation(
                    net.minecraft.world.item.SwingAnimationType.STAB, 6))
            .attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 5.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -3.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE,
                    new AttributeModifier(id("tempered_water_crystal_range"), -0.5, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(id("tempered_water_crystal_speed"), 0.05, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(ForgeMod.SWIM_SPEED.getHolder().get(),
                    new AttributeModifier(id("tempered_water_crystal_swim"), 0.8, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .build())
        )
    );

    // 摧枯朽木：木镐损坏时可能掉落的材料
    public static final RegistryObject<Item> DECAYED_WOOD = ITEMS.register("decayed_wood",
        () -> new Item(new Item.Properties().setId(ITEMS.key("decayed_wood")))
    );

    // 末影粉：末影珍珠在研钵中研磨的产物（1 珍珠 -> 1 末影粉），影化粉的前驱材料（神匠）
    public static final RegistryObject<Item> ENDER_POWDER = ITEMS.register("ender_powder",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ender_powder")))
    );

    // 影化粉专属酿造材料白名单：只有这些材料才认影化粉作燃料，
    // 且它们也只认影化粉。以后新增本模组药水，只需把新酿造材料加进这个标签。
    // 数据文件：data/end_reverie/tags/item/shadow_fuel_ingredients.json
    public static final TagKey<Item> SHADOW_FUEL_INGREDIENTS =
        TagKey.create(Registries.ITEM, id("shadow_fuel_ingredients"));

    // 影化粉：末影风格的材料（神匠）；工作台由末影粉 + 烈焰粉 + 萤石粉合成，
    // 是本模组药水的专属酿造燃料（不能炼原版药水），狂暴末影人有极低概率直接掉落。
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

    // 未知合金：银粉、影化粉、青金石与钻石在新末终端合成的中间材料（神匠）
    public static final RegistryObject<Item> UNKNOWN_ALLOY = ITEMS.register("unknown_alloy",
        () -> new Item(new Item.Properties().setId(ITEMS.key("unknown_alloy")))
    );

    // 山黛青：未知合金在熔炉中长时间煅烧所得的装备/工具材料（神匠）
    public static final RegistryObject<Item> SHAN_DAI_QING = ITEMS.register("shan_dai_qing",
        () -> new Item(new Item.Properties().setId(ITEMS.key("shan_dai_qing")))
    );

    // 白石：天堂位面地下的中期矿物，破坏白石矿（下界合金镐）直接掉落
    public static final RegistryObject<Item> WHITE_STONE = ITEMS.register("white_stone",
        () -> new Item(new Item.Properties().setId(ITEMS.key("white_stone")))
    );

    // 白鞘：墨均的剑鞘，10 山黛青 + 1 白石在新末终端合成（材料）
    public static final RegistryObject<Item> WHITE_SCABBARD = ITEMS.register("white_scabbard",
        () -> new Item(new Item.Properties().setId(ITEMS.key("white_scabbard")))
    );

    // 银骨：银锭在炼狱厨子中以活髓之柄为燃料烧炼所得（神匠）
    public static final RegistryObject<Item> SILVER_BONE = ITEMS.register("silver_bone",
        () -> new Item(new Item.Properties().setId(ITEMS.key("silver_bone")))
    );

    // 神器手柄：银骨与 8 山黛青在新末终端合成的神器材料（神匠）
    public static final RegistryObject<Item> ARTIFACT_HANDLE = ITEMS.register("artifact_handle",
        () -> new Item(new Item.Properties().setId(ITEMS.key("artifact_handle")))
    );

    // 墨均链：压缩铁块（64 铁块）→ 黑铁锭；墨石、黑碧玺、黑铁锭合成剑身；剑身 + 阴阳玉 + 神器手柄 + 白鞘合成墨均
    public static final RegistryObject<Item> BLACK_IRON_INGOT = ITEMS.register("black_iron_ingot",
        () -> new Item(new Item.Properties().setId(ITEMS.key("black_iron_ingot")))
    );
    public static final RegistryObject<Item> MOJUN_BLADE = ITEMS.register("mojun_blade",
        () -> new Item(new Item.Properties().setId(ITEMS.key("mojun_blade")))
    );
    public static final RegistryObject<Item> YIN_YANG_JADE = ITEMS.register("yin_yang_jade",
        () -> new Item(new Item.Properties().setId(ITEMS.key("yin_yang_jade")))
    );
    // 墨均：基础伤害 70、攻速 +10、耐久 20000；连击增伤提速、命中放缓、第一人称水墨切换动画
    public static final RegistryObject<Item> MOJUN = ITEMS.register("mojun",
        () -> new MojunItem(new Item.Properties()
            .setId(ITEMS.key("mojun"))
            .sword(ToolMaterial.IRON, 69.0F, 10.0F) // 玩家基础 1 + 69 = 70 点伤害；攻速 4 + 10 = 14
            .durability(20000)
            .fireResistant())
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

    // 研钵：工具定位。主手持银丝右键掉落 3 银粉，或手持末影珍珠右键掉落 1 末影粉（参考堆肥桶）。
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

    /** 电系伤害类型（参数照抄原版 lightning_bolt，死亡播报走电系通用文案）。 */
    public static final ResourceKey<DamageType> ELECTRIC_DAMAGE =
        ResourceKey.create(Registries.DAMAGE_TYPE, id("electric"));

    /** 孪生恐惧面板外 14 点龙息魔法伤害：经非替换标签绕过护甲与保护附魔，确保实吃。 */
    public static final ResourceKey<DamageType> TWIN_MAGIC_DAMAGE_TYPE =
        ResourceKey.create(Registries.DAMAGE_TYPE, id("twin_dragon_breath"));

    /** 龙族伤害：龙息云、龙息弹、阴燃与龙息附伤的专属独立伤害属性，无视护甲与保护，亡灵照常扣血。 */
    public static final ResourceKey<DamageType> DRAGON_DAMAGE_TYPE =
        ResourceKey.create(Registries.DAMAGE_TYPE, id("dragon_damage"));

    /** 虚空伤害：格式化裁世之刃专属（1000 点基础伤害 / 死亡回归终结），无视护甲与附魔。 */
    public static final ResourceKey<DamageType> VOID_DAMAGE_TYPE =
        ResourceKey.create(Registries.DAMAGE_TYPE, id("void_damage"));

    /** 裂痕碾杀：格式化裁世之刃右键峡谷裂痕扫过的生物，死亡播报「XXX 归于尘埃」。 */
    public static final ResourceKey<DamageType> CLEAVE_DUST_DAMAGE =
        ResourceKey.create(Registries.DAMAGE_TYPE, id("cleave_dust"));

    /** 龙族标签：末影龙与海龙欧格娜，享受龙族伤害原值，其他生物吃 1.5 倍。 */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> DRAGON_TYPE_TAG =
        net.minecraft.tags.TagKey.create(Registries.ENTITY_TYPE, id("dragon"));

    // 紫电绀澜：银矛的下界合金升级，攻速 2.23、耐久 1162、电系伤害
    public static final ToolMaterial VIOLET_SURGE_MATERIAL = new ToolMaterial(
        BlockTags.INCORRECT_FOR_STONE_TOOL, 320, 5.0F, 2.5F, 18, SILVER_TOOL_MATERIALS
    );
    public static final RegistryObject<Item> VIOLET_SURGE = ITEMS.register("violet_surge",
        () -> new VioletSurgeItem(new Item.Properties().setId(ITEMS.key("violet_surge"))
            .spear(
                VIOLET_SURGE_MATERIAL,
                1.0F / 2.23F,
                0.95F, 0.6F, 2.5F, 8.0F, 6.75F, 5.1F, 11.25F, 4.6F
            )
            .durability(1162)
            .component(DataComponents.DAMAGE_TYPE, new EitherHolder<>(ELECTRIC_DAMAGE))
            .fireResistant()
        )
    );

    // 钢铁意志：铁镐的下界合金升级（下界合金级挖掘、耐久 2031，攻速沿用铁镐）
    public static final RegistryObject<Item> IRON_WILL = ITEMS.register("iron_will",
        () -> new Item(new Item.Properties().setId(ITEMS.key("iron_will"))
            .pickaxe(ToolMaterial.NETHERITE, 0.0F, -2.8F)
            .fireResistant()
        )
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

    // ==================== 百灵合金 + 超越模板 + 百灵合金套（下界合金打底，核心镶嵌带金纹路的山黛青） ====================
    // 百灵合金：下界合金锭与山黛青熔合所得的合金锭（带金纹路），用于打造超越模板与修复百灵合金套
    public static final RegistryObject<Item> BAILING_ALLOY = ITEMS.register("bailing_alloy",
        () -> new Item(new Item.Properties().setId(ITEMS.key("bailing_alloy")).fireResistant())
    );

    // 超越模板：锻造台升级模板，模板 + 下界合金盔甲 + 山黛青 -> 百灵合金套
    public static final RegistryObject<Item> TRANSCENDENCE_TEMPLATE = ITEMS.register("transcendence_template",
        () -> new SmithingTemplateItem(
            Component.translatable("item.end_reverie.transcendence_template.applies_to"),
            Component.translatable("item.end_reverie.transcendence_template.ingredients"),
            Component.translatable("item.end_reverie.transcendence_template.base_slot_description"),
            Component.translatable("item.end_reverie.transcendence_template.additions_slot_description"),
            List.of(
                Identifier.withDefaultNamespace("container/slot/helmet"),
                Identifier.withDefaultNamespace("container/slot/chestplate"),
                Identifier.withDefaultNamespace("container/slot/leggings"),
                Identifier.withDefaultNamespace("container/slot/boots")
            ),
            List.of(Identifier.withDefaultNamespace("container/slot/ingot")),
            new Item.Properties().setId(ITEMS.key("transcendence_template"))
        )
    );

    // 百灵合金套修复材料：山黛青
    public static final TagKey<Item> BAILING_ARMOR_REPAIR =
        TagKey.create(Registries.ITEM, id("bailing_armor_repair"));
    public static final ResourceKey<EquipmentAsset> BAILING_EQUIPMENT_ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, id("bailing"));

    // 下界合金材料基数 37 × 2 = 74（每件耐久直接翻倍）；护甲值每件 +2；
    // 附魔亲和 15 × 2 = 30；韧性 3.0 × 2 = 6.0；击退抗性 0.1 × 2 = 0.2
    public static final ArmorMaterial BAILING_ARMOR_MATERIAL = new ArmorMaterial(
        74,
        Map.of(
            ArmorType.BOOTS, 5,
            ArmorType.LEGGINGS, 8,
            ArmorType.CHESTPLATE, 10,
            ArmorType.HELMET, 5,
            ArmorType.BODY, 21
        ),
        30,
        SoundEvents.ARMOR_EQUIP_NETHERITE,
        6.0F,
        0.2F,
        BAILING_ARMOR_REPAIR,
        BAILING_EQUIPMENT_ASSET
    );

    // 每件额外提供 0.5 点亡灵属性抗性（四件齐全 2 点 = 减免 40% 亡灵伤害）
    public static final RegistryObject<Item> BAILING_HELMET = ITEMS.register("bailing_helmet",
        () -> new Item(new Item.Properties().setId(ITEMS.key("bailing_helmet"))
            .humanoidArmor(BAILING_ARMOR_MATERIAL, ArmorType.HELMET)
            .attributes(UndeadResistance.armorAttributes(ArmorType.HELMET, 5, 6.0, 0.2))
            .fireResistant())
    );
    public static final RegistryObject<Item> BAILING_CHESTPLATE = ITEMS.register("bailing_chestplate",
        () -> new Item(new Item.Properties().setId(ITEMS.key("bailing_chestplate"))
            .humanoidArmor(BAILING_ARMOR_MATERIAL, ArmorType.CHESTPLATE)
            .attributes(UndeadResistance.armorAttributes(ArmorType.CHESTPLATE, 10, 6.0, 0.2))
            .fireResistant())
    );
    public static final RegistryObject<Item> BAILING_LEGGINGS = ITEMS.register("bailing_leggings",
        () -> new Item(new Item.Properties().setId(ITEMS.key("bailing_leggings"))
            .humanoidArmor(BAILING_ARMOR_MATERIAL, ArmorType.LEGGINGS)
            .attributes(UndeadResistance.armorAttributes(ArmorType.LEGGINGS, 8, 6.0, 0.2))
            .fireResistant())
    );
    public static final RegistryObject<Item> BAILING_BOOTS = ITEMS.register("bailing_boots",
        () -> new Item(new Item.Properties().setId(ITEMS.key("bailing_boots"))
            .humanoidArmor(BAILING_ARMOR_MATERIAL, ArmorType.BOOTS)
            .attributes(UndeadResistance.armorAttributes(ArmorType.BOOTS, 5, 6.0, 0.2))
            .fireResistant())
    );

    // ==================== 沉重套装（压缩铁块 + 原版沉重核心） ====================
    // 沉重套装修复材料：压缩铁块、原版沉重核心
    public static final TagKey<Item> HEAVY_ARMOR_REPAIR =
        TagKey.create(Registries.ITEM, id("heavy_armor_repair"));
    public static final ResourceKey<EquipmentAsset> HEAVY_EQUIPMENT_ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, id("heavy"));

    // 耐久基数 37（同下界合金），逐件覆写为 407/592/555/481；护甲值照搬铁套 头2/胸6/腿5/靴2
    public static final ArmorMaterial HEAVY_ARMOR_MATERIAL = new ArmorMaterial(
        37,
        Map.of(
            ArmorType.BOOTS, 2,
            ArmorType.LEGGINGS, 5,
            ArmorType.CHESTPLATE, 6,
            ArmorType.HELMET, 2,
            ArmorType.BODY, 5
        ),
        15,
        SoundEvents.ARMOR_EQUIP_NETHERITE,
        3.0F,
        0.0F,
        HEAVY_ARMOR_REPAIR,
        HEAVY_EQUIPMENT_ASSET
    );

    public static final RegistryObject<Item> HEAVY_HELMET = ITEMS.register("heavy_helmet",
        () -> new Item(new Item.Properties().setId(ITEMS.key("heavy_helmet"))
            .humanoidArmor(HEAVY_ARMOR_MATERIAL, ArmorType.HELMET).durability(407).fireResistant())
    );
    public static final RegistryObject<Item> HEAVY_CHESTPLATE = ITEMS.register("heavy_chestplate",
        () -> new Item(new Item.Properties().setId(ITEMS.key("heavy_chestplate"))
            .humanoidArmor(HEAVY_ARMOR_MATERIAL, ArmorType.CHESTPLATE).durability(592).fireResistant())
    );
    public static final RegistryObject<Item> HEAVY_LEGGINGS = ITEMS.register("heavy_leggings",
        () -> new Item(new Item.Properties().setId(ITEMS.key("heavy_leggings"))
            .humanoidArmor(HEAVY_ARMOR_MATERIAL, ArmorType.LEGGINGS).durability(555).fireResistant())
    );
    public static final RegistryObject<Item> HEAVY_BOOTS = ITEMS.register("heavy_boots",
        () -> new Item(new Item.Properties().setId(ITEMS.key("heavy_boots"))
            .humanoidArmor(HEAVY_ARMOR_MATERIAL, ArmorType.BOOTS).durability(481).fireResistant())
    );
    // 渊海重弓：自带重型箭、拉弓定身、40 点伤害 + 水流/减速/流血/3×3 破坏/5 秒锁定必中
    public static final RegistryObject<Item> ABYSSAL_HEAVY_BOW = ITEMS.register("abyssal_heavy_bow",
        () -> new io.github.dasylound.end_reverie.item.AbyssalHeavyBowItem(
            new Item.Properties().setId(ITEMS.key("abyssal_heavy_bow"))
                .durability(2031).fireResistant())
    );
    // 弹反长钺：长柄大钺，15 点伤害（玩家基础 1 + 14），右键格挡反弹 + 跃起四格
    public static final TagKey<Item> PARRY_HALBERD_REPAIR =
        TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "parry_halberd_repair"));
    public static final ToolMaterial PARRY_HALBERD_MATERIAL = new ToolMaterial(
        net.minecraft.tags.BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 2031, 6.0F, 0.0F, 18,
        PARRY_HALBERD_REPAIR
    );
    public static final RegistryObject<Item> PARRY_HALBERD = ITEMS.register("parry_halberd",
        () -> new io.github.dasylound.end_reverie.item.ParryHalberdItem(
            new Item.Properties().setId(ITEMS.key("parry_halberd"))
                .axe(PARRY_HALBERD_MATERIAL, 14.0F, -3.0F)
                .durability(2031).fireResistant())
    );
    // 末影手里剑：可堆叠 20，左键 4 点伤害，右键蓄力直线掷出
    public static final RegistryObject<Item> END_SHURIKEN = ITEMS.register("end_shuriken",
        () -> new io.github.dasylound.end_reverie.item.EndShurikenItem(
            new Item.Properties().setId(ITEMS.key("end_shuriken")))
    );
    public static final RegistryObject<EntityType<EndShurikenProjectile>> END_SHURIKEN_PROJECTILE =
        ENTITY_TYPES.register("end_shuriken_projectile",
            () -> EntityType.Builder.<EndShurikenProjectile>of(EndShurikenProjectile::new, MobCategory.MISC)
                .sized(0.35F, 0.35F)
                .clientTrackingRange(64)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("end_shuriken_projectile")))
        );
    // 回魂末影珠：重生后使用，朝任意方向抛出，落地后传送回上次死亡点
    public static final RegistryObject<Item> SOUL_RETURN_ENDER_PEARL = ITEMS.register("soul_return_ender_pearl",
        () -> new io.github.dasylound.end_reverie.item.SoulReturnPearlItem(
            new Item.Properties().setId(ITEMS.key("soul_return_ender_pearl")).stacksTo(16))
    );
    public static final RegistryObject<EntityType<SoulReturnPearlEntity>> SOUL_RETURN_PEARL_ENTITY =
        ENTITY_TYPES.register("soul_return_ender_pearl",
            () -> EntityType.Builder.<SoulReturnPearlEntity>of(SoulReturnPearlEntity::new, MobCategory.MISC)
                .sized(0.35F, 0.35F)
                .clientTrackingRange(64)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("soul_return_ender_pearl")))
        );
    // 蟾宫望月夺云：玉白色三发弓，药水金色名字，2000 耐久自带无限，暂无法制作
    public static final RegistryObject<Item> MOON_PALACE_BOW = ITEMS.register("moon_palace_bow",
        () -> new io.github.dasylound.end_reverie.item.MoonPalaceBowItem(
            new Item.Properties().setId(ITEMS.key("moon_palace_bow"))
                .durability(2000).enchantable(20))
    );
    public static final RegistryObject<EntityType<MoonHookProjectile>> MOON_HOOK_PROJECTILE =
        ENTITY_TYPES.register("moon_hook_projectile",
            () -> EntityType.Builder.<MoonHookProjectile>of(MoonHookProjectile::new, MobCategory.MISC)
                .sized(0.35F, 0.35F)
                .clientTrackingRange(64)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("moon_hook_projectile")))
        );
    // 葬枯枝爪：十三根摧枯朽木三叉戟合成，无耐久，7 点伤害
    public static final RegistryObject<Item> WITHERED_BRANCH_CLAW = ITEMS.register("withered_branch_claw",
        () -> new io.github.dasylound.end_reverie.item.WitheredBranchClawItem(
            new Item.Properties().setId(ITEMS.key("withered_branch_claw")))
    );
    // 枯木异象实体：0 枯树 / 1 枯手骨 / 2 枯藤 / 3 木龙
    public static final RegistryObject<EntityType<WitheredEffectEntity>> WITHERED_EFFECT =
        ENTITY_TYPES.register("withered_effect",
            () -> EntityType.Builder.<WitheredEffectEntity>of(WitheredEffectEntity::new, MobCategory.MISC)
                .sized(12.0F, 72.0F)
                .clientTrackingRange(128)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("withered_effect")))
        );

    // 末影龙必掉战利品：龙骨 1、扭曲龙心 1、影化狂鳞 2
    public static final RegistryObject<Item> DRAGON_BONE = ITEMS.register("dragon_bone",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_bone")))
    );
    public static final RegistryObject<Item> TWISTED_DRAGON_HEART = ITEMS.register("twisted_dragon_heart",
        () -> new Item(new Item.Properties().setId(ITEMS.key("twisted_dragon_heart")))
    );
    public static final RegistryObject<Item> SHADOW_FRENZY_SCALE = ITEMS.register("shadow_frenzy_scale",
        () -> new Item(new Item.Properties().setId(ITEMS.key("shadow_frenzy_scale")))
    );

    // 格式化终焉龙晶：创造栏专属，保留第一版投掷引爆效果，生存无法获取（无配方），可作合成素材
    public static final RegistryObject<Item> FORMATTED_END_DRAGON_CRYSTAL = ITEMS.register(
        "formatted_end_dragon_crystal",
        () -> new io.github.dasylound.end_reverie.item.FormattedDragonCrystalItem(
            new Item.Properties().setId(ITEMS.key("formatted_end_dragon_crystal")))
    );
    public static final RegistryObject<EntityType<FormattedDragonCrystalProjectile>> FORMATTED_END_DRAGON_CRYSTAL_PROJECTILE =
        ENTITY_TYPES.register("formatted_end_dragon_crystal_projectile",
            () -> EntityType.Builder.<FormattedDragonCrystalProjectile>of(FormattedDragonCrystalProjectile::new, MobCategory.MISC)
                .sized(0.45F, 0.45F)
                .clientTrackingRange(96)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("formatted_end_dragon_crystal_projectile")))
        );
    public static final RegistryObject<EntityType<FormattedDragonCrystalRootsEntity>> FORMATTED_END_DRAGON_CRYSTAL_ROOTS =
        ENTITY_TYPES.register("formatted_end_dragon_crystal_roots",
            () -> EntityType.Builder.<FormattedDragonCrystalRootsEntity>of(FormattedDragonCrystalRootsEntity::new, MobCategory.MISC)
                .sized(0.1F, 0.1F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("formatted_end_dragon_crystal_roots")))
        );
    // 终焉龙晶：末影水晶+龙形终极材料，右键投掷 3 秒引爆，亦可继续作为合成素材
    public static final RegistryObject<Item> END_DRAGON_CRYSTAL = ITEMS.register("end_dragon_crystal",
        () -> new io.github.dasylound.end_reverie.item.EndDragonCrystalItem(
            new Item.Properties().setId(ITEMS.key("end_dragon_crystal")))
    );
    public static final RegistryObject<EntityType<EndDragonCrystalProjectile>> END_DRAGON_CRYSTAL_PROJECTILE =
        ENTITY_TYPES.register("end_dragon_crystal_projectile",
            () -> EntityType.Builder.<EndDragonCrystalProjectile>of(EndDragonCrystalProjectile::new, MobCategory.MISC)
                .sized(0.45F, 0.45F)
                .clientTrackingRange(96)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("end_dragon_crystal_projectile")))
        );
    public static final RegistryObject<EntityType<EndDragonCrystalRootsEntity>> END_DRAGON_CRYSTAL_ROOTS =
        ENTITY_TYPES.register("end_dragon_crystal_roots",
            () -> EntityType.Builder.<EndDragonCrystalRootsEntity>of(EndDragonCrystalRootsEntity::new, MobCategory.MISC)
                .sized(0.1F, 0.1F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("end_dragon_crystal_roots")))
        );

    // 终焉末地权杖：无耐久召唤利器 + 末影仆从 / 末影狂暴仆从 / 珍珠 / 白色光束
    public static final RegistryObject<Item> ENDMAN_STAFF = ITEMS.register("enderman_staff",
        () -> new io.github.dasylound.end_reverie.item.EndermanStaffItem(
            new Item.Properties().setId(ITEMS.key("enderman_staff")))
    );
    public static final RegistryObject<EntityType<EndermanServantEntity>> ENDMAN_SERVANT =
        ENTITY_TYPES.register("enderman_servant",
            () -> EntityType.Builder.<EndermanServantEntity>of(EndermanServantEntity::new, MobCategory.MISC)
                .sized(0.6F, 2.9F)
                .clientTrackingRange(64)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("enderman_servant")))
        );
    public static final RegistryObject<EntityType<FrenziedEndermanServantEntity>> FRENZIED_ENDMAN_SERVANT =
        ENTITY_TYPES.register("frenzied_enderman_servant",
            () -> EntityType.Builder.<FrenziedEndermanServantEntity>of(FrenziedEndermanServantEntity::new, MobCategory.MISC)
                .sized(0.6F, 2.9F)
                .clientTrackingRange(64)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("frenzied_enderman_servant")))
        );
    public static final RegistryObject<EntityType<EndermanStaffPearlEntity>> ENDERMAN_STAFF_PEARL =
        ENTITY_TYPES.register("enderman_staff_pearl",
            () -> EntityType.Builder.<EndermanStaffPearlEntity>of(EndermanStaffPearlEntity::new, MobCategory.MISC)
                .sized(0.35F, 0.35F)
                .clientTrackingRange(96)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("enderman_staff_pearl")))
        );
    public static final RegistryObject<EntityType<ServantEnderPearlEntity>> SERVANT_ENDER_PEARL =
        ENTITY_TYPES.register("servant_ender_pearl",
            () -> EntityType.Builder.<ServantEnderPearlEntity>of(ServantEnderPearlEntity::new, MobCategory.MISC)
                .sized(0.35F, 0.35F)
                .clientTrackingRange(64)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("servant_ender_pearl")))
        );
    public static final RegistryObject<EntityType<EndermanStaffBeamEntity>> ENDERMAN_STAFF_BEAM =
        ENTITY_TYPES.register("enderman_staff_beam",
            () -> EntityType.Builder.<EndermanStaffBeamEntity>of(EndermanStaffBeamEntity::new, MobCategory.MISC)
                .sized(0.1F, 0.1F)
                .clientTrackingRange(96)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("enderman_staff_beam")))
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

    // 吸血鬼掉落物：吸血鬼之心（下级/高级通用）、该隐族石板（仅高级吸血鬼 20%）、血封眼眸（仅高级吸血鬼 5%）
    public static final RegistryObject<Item> VAMPIRE_HEART = ITEMS.register("vampire_heart",
        () -> new Item(new Item.Properties().setId(ITEMS.key("vampire_heart")))
    );
    public static final RegistryObject<Item> CAIN_TABLET = ITEMS.register("cain_tablet",
        () -> new Item(new Item.Properties().setId(ITEMS.key("cain_tablet")))
    );
    public static final RegistryObject<Item> BLOOD_SEALED_EYES = ITEMS.register("blood_sealed_eyes",
        () -> new BloodSealedEyesItem(new Item.Properties().setId(ITEMS.key("blood_sealed_eyes")))
    );

    // 狼人掉落物：都蓝眼眸 10%、野性指爪 50%、狼人皮毛 100%
    // 都蓝眼眸不可直接食用，只能作为酿造材料
    public static final RegistryObject<Item> AZURE_EYES = ITEMS.register("azure_eyes",
        () -> new Item(new Item.Properties().setId(ITEMS.key("azure_eyes")))
    );

    // 苍蓝生命药水：粗制药水 + 都蓝眼眸酿造，饮下后永久 +2 生命 / +1 护甲
    public static final RegistryObject<Item> AZURE_LIFE_POTION = ITEMS.register("azure_life_potion",
        () -> new AzureLifePotionItem(new Item.Properties().setId(ITEMS.key("azure_life_potion"))
            .stacksTo(1)
            .component(DataComponents.CONSUMABLE, Consumables.DEFAULT_DRINK)
            .usingConvertsTo(Items.GLASS_BOTTLE))
    );
    public static final RegistryObject<Item> WILD_CLAWS = ITEMS.register("wild_claws",
        () -> new Item(new Item.Properties().setId(ITEMS.key("wild_claws")))
    );
    public static final RegistryObject<Item> WEREWOLF_FUR = ITEMS.register("werewolf_fur",
        () -> new Item(new Item.Properties().setId(ITEMS.key("werewolf_fur")))
    );

    // 石像鬼掉落物：石像鬼之核 20%、石像鬼之角 80%
    public static final RegistryObject<Item> GARGOYLE_CORE = ITEMS.register("gargoyle_core",
        () -> new Item(new Item.Properties().setId(ITEMS.key("gargoyle_core")))
    );
    public static final RegistryObject<Item> GARGOYLE_HORN = ITEMS.register("gargoyle_horn",
        () -> new Item(new Item.Properties().setId(ITEMS.key("gargoyle_horn")))
    );

    // 冰雪女皇交易材料（冰原之心 / 霜降石角）：桌面 16×16 图标原样导入
    public static final RegistryObject<Item> ICE_HEART = ITEMS.register("ice_heart",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ice_heart")))
    );
    public static final RegistryObject<Item> FROST_HORN = ITEMS.register("frost_horn",
        () -> new Item(new Item.Properties().setId(ITEMS.key("frost_horn")))
    );

    // 怪力腕足：图洛美罗掉落的材料，可作药水材料；与野性指爪、银粉合成怪力药引
    public static final RegistryObject<Item> MIGHTY_TENTACLE = ITEMS.register("mighty_tentacle",
        () -> new Item(new Item.Properties().setId(ITEMS.key("mighty_tentacle")))
    );
    // 怪力药引：三种材料合一，放入酿造台与粗制药水炼成怪力药水
    public static final RegistryObject<Item> MIGHTY_BREW_BASE = ITEMS.register("mighty_brew_base",
        () -> new Item(new Item.Properties().setId(ITEMS.key("mighty_brew_base")))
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

    // ==================== 宝石与矿石 ====================
    // 五个宝石：纯材料，可堆叠 64。瑟瑟/托帕石进 c:gems 公共标签，其余进自建标签。
    public static final RegistryObject<Item> SAPPHIRE = ITEMS.register("sapphire",
        () -> new Item(new Item.Properties().setId(ITEMS.key("sapphire"))));
    public static final RegistryObject<Item> TOPAZ = ITEMS.register("topaz",
        () -> new Item(new Item.Properties().setId(ITEMS.key("topaz"))));
    public static final RegistryObject<Item> GARNET = ITEMS.register("garnet",
        () -> new Item(new Item.Properties().setId(ITEMS.key("garnet"))));
    public static final RegistryObject<Item> BLACK_TOURMALINE = ITEMS.register("black_tourmaline",
        () -> new Item(new Item.Properties().setId(ITEMS.key("black_tourmaline"))));
    public static final RegistryObject<Item> MOONSTONE = ITEMS.register("moonstone",
        () -> new Item(new Item.Properties().setId(ITEMS.key("moonstone"))));

    // 石晶（灰绿色水晶，末影水晶炸碎特定岩石时小概率掉落）与晶影泪（末影水晶在炼狱厨子里长时烧炼产物）
    public static final RegistryObject<Item> STONE_CRYSTAL = ITEMS.register("stone_crystal",
        () -> new Item(new Item.Properties().setId(ITEMS.key("stone_crystal"))));
    public static final RegistryObject<Item> CRYSTAL_SHADOW_TEAR = ITEMS.register("crystal_shadow_tear",
        () -> new Item(new Item.Properties().setId(ITEMS.key("crystal_shadow_tear"))));

    // 三种矿石：照搬银矿（硬度3.0/3.0、石头声、需铁级工具、0经验），掉落由 loot table 控制
    public static final RegistryObject<Block> SAPPHIRE_ORE = BLOCKS.register("sapphire_ore",
        () -> new DropExperienceBlock(ConstantInt.of(0), BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("sapphire_ore"))
            .mapColor(MapColor.STONE)
            .requiresCorrectToolForDrops()
            .strength(3.0F, 3.0F)
        ));
    public static final RegistryObject<Block> BLACK_TOURMALINE_ORE = BLOCKS.register("black_tourmaline_ore",
        () -> new DropExperienceBlock(ConstantInt.of(0), BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("black_tourmaline_ore"))
            .mapColor(MapColor.STONE)
            .requiresCorrectToolForDrops()
            .strength(3.0F, 3.0F)
        ));
    public static final RegistryObject<Block> MOONSTONE_ORE = BLOCKS.register("moonstone_ore",
        () -> new DropExperienceBlock(ConstantInt.of(0), BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("moonstone_ore"))
            .mapColor(MapColor.STONE)
            .requiresCorrectToolForDrops()
            .strength(3.0F, 3.0F)
        ));
    public static final RegistryObject<Item> SAPPHIRE_ORE_ITEM = ITEMS.register("sapphire_ore",
        () -> new BlockItem(SAPPHIRE_ORE.get(), new Item.Properties().setId(ITEMS.key("sapphire_ore"))));
    public static final RegistryObject<Item> BLACK_TOURMALINE_ORE_ITEM = ITEMS.register("black_tourmaline_ore",
        () -> new BlockItem(BLACK_TOURMALINE_ORE.get(), new Item.Properties().setId(ITEMS.key("black_tourmaline_ore"))));
    public static final RegistryObject<Item> MOONSTONE_ORE_ITEM = ITEMS.register("moonstone_ore",
        () -> new BlockItem(MOONSTONE_ORE.get(), new Item.Properties().setId(ITEMS.key("moonstone_ore"))));

    // 白石矿：照搬下界合金碎片（硬度5.0/抗爆6.0、石头声、需正确工具），0经验。
    // 掉落由 loot table 控制：精准采集掉矿块、下界合金镐掉白石、其他镐掉圆石。
    // 天堂位面尚未实装，暂不配置自然生成，仅注册方块与创造栏。
    public static final RegistryObject<Block> WHITE_STONE_ORE = BLOCKS.register("white_stone_ore",
        () -> new DropExperienceBlock(ConstantInt.of(0), BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("white_stone_ore"))
            .mapColor(MapColor.STONE)
            .requiresCorrectToolForDrops()
            .strength(5.0F, 6.0F)
        ));
    public static final RegistryObject<Item> WHITE_STONE_ORE_ITEM = ITEMS.register("white_stone_ore",
        () -> new BlockItem(WHITE_STONE_ORE.get(), new Item.Properties().setId(ITEMS.key("white_stone_ore"))));

    // 地狱铁矿：只生长在地狱岩浆湖中（NetherIronOreFeature），硬度 4.0/抗爆 6.0，
    // 需铁级工具开采，0 经验；自带 7 级微光方便在岩浆里辨认。
    public static final RegistryObject<Block> NETHER_IRON_ORE = BLOCKS.register("nether_iron_ore",
        () -> new DropExperienceBlock(ConstantInt.of(0), BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("nether_iron_ore"))
            .mapColor(MapColor.STONE)
            .requiresCorrectToolForDrops()
            .strength(4.0F, 6.0F)
            .sound(SoundType.NETHER_ORE)
            .lightLevel(state -> 7)
        ));
    public static final RegistryObject<Item> NETHER_IRON_ORE_ITEM = ITEMS.register("nether_iron_ore",
        () -> new BlockItem(NETHER_IRON_ORE.get(), new Item.Properties().setId(ITEMS.key("nether_iron_ore"))));
    // 粗地狱铁：挖矿掉落物；只能靠末狱亘古之炉 + 龙息烧成龙息铁锭，普通熔炉无效。
    public static final RegistryObject<Item> RAW_NETHER_IRON = ITEMS.register("raw_nether_iron",
        () -> new Item(new Item.Properties().setId(ITEMS.key("raw_nether_iron"))));
    public static final RegistryObject<Item> DRAGON_BREATH_IRON_INGOT = ITEMS.register("dragon_breath_iron_ingot",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_breath_iron_ingot"))));

    // 龙息剑链：龙骨柄 + 2 龙息铁锭 + 一圈龙息 → 龙息剑（15 伤 + 5 龙息魔伤，耐久 1200）
    public static final RegistryObject<Item> DRAGON_BREATH_SWORD = ITEMS.register("dragon_breath_sword",
        () -> new io.github.dasylound.end_reverie.item.DragonBreathSwordItem(
            new Item.Properties().setId(ITEMS.key("dragon_breath_sword"))
                .sword(ToolMaterial.NETHERITE, 14.0F, -2.4F) // 玩家基础 1 + 14 = 15
                .durability(1200)
                .fireResistant()
        ));
    // 生龙鳞锭：影化狂鳞 + 龙息铁锭；需送末狱亘古之炉以龙息烧成龙鳞锭
    public static final RegistryObject<Item> RAW_DRAGON_SCALE_INGOT = ITEMS.register("raw_dragon_scale_ingot",
        () -> new Item(new Item.Properties().setId(ITEMS.key("raw_dragon_scale_ingot"))));
    public static final RegistryObject<Item> DRAGON_SCALE_INGOT = ITEMS.register("dragon_scale_ingot",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_scale_ingot"))));
    // 龙息鳞刃·孪生恐惧：终端中心龙息剑、左右山黛青、上方两龙鳞锭、下方龙骨
    public static final RegistryObject<Item> DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR =
        ITEMS.register("dragon_breath_scale_blade_twin_terror",
        () -> new io.github.dasylound.end_reverie.item.TwinTerrorBladeItem(
            new Item.Properties().setId(ITEMS.key("dragon_breath_scale_blade_twin_terror"))
                .sword(ToolMaterial.NETHERITE, 9.0F, -2.0F) // 玩家基础 1 + 9 = 10，双击
                .durability(10000)
                .fireResistant()
        ));
    // 龙炎·终末赭霆裁世：四色名、两颗绑定终焉龙晶、左键天罚/下蹲格挡/右键三向岩浆地刺/拒死回归
    public static final RegistryObject<Item> FINAL_OCHRE_THUNDER_BLADE =
        ITEMS.register("final_ochre_thunder_blade",
        () -> new io.github.dasylound.end_reverie.item.FinalOchreThunderBladeItem(
            new Item.Properties().setId(ITEMS.key("final_ochre_thunder_blade"))
                .sword(ToolMaterial.NETHERITE, 14.0F, -2.4F) // 玩家基础 1 + 14 = 15
                .durability(20000)
                .fireResistant()
        ));
    // 两颗终焉龙晶耗尽后裁世之刃破损形态，需放终极合成台并用 2 颗终焉龙晶修复
    public static final RegistryObject<Item> BROKEN_FINAL_OCHRE_THUNDER_BLADE =
        ITEMS.register("broken_final_ochre_thunder_blade",
        () -> new Item(new Item.Properties().setId(ITEMS.key("broken_final_ochre_thunder_blade"))
            .durability(20000)
            .fireResistant()
        ));
    // 格式化裁世之刃（创造武器）：面板 1000 点虚空伤害，雷暴/龙息、峡谷裂痕+天裂灌浆、格式化死亡回归
    public static final RegistryObject<Item> FORMATTED_CLEAVE_BLADE =
        ITEMS.register("formatted_cleave_blade",
        () -> new io.github.dasylound.end_reverie.item.FormattedCleaveBladeItem(
            new Item.Properties().setId(ITEMS.key("formatted_cleave_blade"))
                .sword(ToolMaterial.NETHERITE, 19.0F, -2.4F) // 玩家基础 1 + 19 = 20 点虚空伤害
                .durability(20000)
                .fireResistant()
        ));
    public static final RegistryObject<EntityType<DragonBreathBoltEntity>> DRAGON_BREATH_BOLT =
        ENTITY_TYPES.register("dragon_breath_bolt",
            () -> EntityType.Builder.<DragonBreathBoltEntity>of(DragonBreathBoltEntity::new, MobCategory.MISC)
                .sized(0.4F, 0.4F)
                .clientTrackingRange(96)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("dragon_breath_bolt")))
        );

    // ==================== 龙息模板 + 龙息合金装 ====================
    // 龙息模板：龙息铁锭围一圈超越模板；用于锻造台把百灵合金装升级为龙息合金装
    public static final RegistryObject<Item> DRAGON_BREATH_TEMPLATE = ITEMS.register("dragon_breath_template",
        () -> new SmithingTemplateItem(
            Component.translatable("item.end_reverie.dragon_breath_template.applies_to"),
            Component.translatable("item.end_reverie.dragon_breath_template.ingredients"),
            Component.translatable("item.end_reverie.dragon_breath_template.base_slot_description"),
            Component.translatable("item.end_reverie.dragon_breath_template.additions_slot_description"),
            List.of(
                Identifier.withDefaultNamespace("container/slot/helmet"),
                Identifier.withDefaultNamespace("container/slot/chestplate"),
                Identifier.withDefaultNamespace("container/slot/leggings"),
                Identifier.withDefaultNamespace("container/slot/boots")
            ),
            List.of(Identifier.withDefaultNamespace("container/slot/ingot")),
            new Item.Properties().setId(ITEMS.key("dragon_breath_template"))
        )
    );
    // 龙息合金装修复材料：龙息铁锭
    public static final TagKey<Item> DRAGON_BREATH_ARMOR_REPAIR =
        TagKey.create(Registries.ITEM, id("dragon_breath_armor_repair"));
    public static final ResourceKey<EquipmentAsset> DRAGON_BREATH_EQUIPMENT_ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, id("dragon_breath"));

    // 百灵合金装基数 74：龙息合金装每部位护甲 +1（6/11/9/6），逐件耐久 +100（914/1284/1210/1062）
    public static final ArmorMaterial DRAGON_BREATH_ARMOR_MATERIAL = new ArmorMaterial(
        74,
        Map.of(
            ArmorType.BOOTS, 6,
            ArmorType.LEGGINGS, 9,
            ArmorType.CHESTPLATE, 11,
            ArmorType.HELMET, 6,
            ArmorType.BODY, 23
        ),
        30,
        SoundEvents.ARMOR_EQUIP_NETHERITE,
        6.0F,
        0.2F,
        DRAGON_BREATH_ARMOR_REPAIR,
        DRAGON_BREATH_EQUIPMENT_ASSET
    );

    public static final RegistryObject<Item> DRAGON_BREATH_HELMET = ITEMS.register("dragon_breath_helmet",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_breath_helmet"))
            .humanoidArmor(DRAGON_BREATH_ARMOR_MATERIAL, ArmorType.HELMET)
            .attributes(DragonBreathArmorEvents.armorAttributes(ArmorType.HELMET, 6))
            .durability(914).fireResistant())
    );
    public static final RegistryObject<Item> DRAGON_BREATH_CHESTPLATE = ITEMS.register("dragon_breath_chestplate",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_breath_chestplate"))
            .humanoidArmor(DRAGON_BREATH_ARMOR_MATERIAL, ArmorType.CHESTPLATE)
            .attributes(DragonBreathArmorEvents.armorAttributes(ArmorType.CHESTPLATE, 11))
            .durability(1284).fireResistant())
    );
    public static final RegistryObject<Item> DRAGON_BREATH_LEGGINGS = ITEMS.register("dragon_breath_leggings",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_breath_leggings"))
            .humanoidArmor(DRAGON_BREATH_ARMOR_MATERIAL, ArmorType.LEGGINGS)
            .attributes(DragonBreathArmorEvents.armorAttributes(ArmorType.LEGGINGS, 9))
            .durability(1210).fireResistant())
    );
    public static final RegistryObject<Item> DRAGON_BREATH_BOOTS = ITEMS.register("dragon_breath_boots",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_breath_boots"))
            .humanoidArmor(DRAGON_BREATH_ARMOR_MATERIAL, ArmorType.BOOTS)
            .attributes(DragonBreathArmorEvents.armorAttributes(ArmorType.BOOTS, 6))
            .durability(1062).fireResistant())
    );

    // ==================== 龙鳞合金装 ====================
    // 8 个龙鳞锭围一圈 + 龙息合金任意部位 -> 龙鳞合金装
    // 龙息套基数 +1 护甲（7/12/10/7）、+50 耐久（964/1334/1260/1112）
    public static final TagKey<Item> DRAGON_SCALE_ARMOR_REPAIR =
        TagKey.create(Registries.ITEM, id("dragon_scale_armor_repair"));
    public static final ResourceKey<EquipmentAsset> DRAGON_SCALE_EQUIPMENT_ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, id("dragon_scale"));

    public static final ArmorMaterial DRAGON_SCALE_ARMOR_MATERIAL = new ArmorMaterial(
        79,
        Map.of(
            ArmorType.BOOTS, 7,
            ArmorType.LEGGINGS, 10,
            ArmorType.CHESTPLATE, 12,
            ArmorType.HELMET, 7,
            ArmorType.BODY, 25
        ),
        30,
        SoundEvents.ARMOR_EQUIP_NETHERITE,
        6.0F,
        0.2F,
        DRAGON_SCALE_ARMOR_REPAIR,
        DRAGON_SCALE_EQUIPMENT_ASSET
    );

    public static final RegistryObject<Item> DRAGON_SCALE_HELMET = ITEMS.register("dragon_scale_helmet",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_scale_helmet"))
            .humanoidArmor(DRAGON_SCALE_ARMOR_MATERIAL, ArmorType.HELMET)
            .attributes(DragonScaleArmorEvents.armorAttributes(ArmorType.HELMET, 7))
            .durability(964).fireResistant())
    );
    public static final RegistryObject<Item> DRAGON_SCALE_CHESTPLATE = ITEMS.register("dragon_scale_chestplate",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_scale_chestplate"))
            .humanoidArmor(DRAGON_SCALE_ARMOR_MATERIAL, ArmorType.CHESTPLATE)
            .attributes(DragonScaleArmorEvents.armorAttributes(ArmorType.CHESTPLATE, 12))
            .durability(1334).fireResistant())
    );
    public static final RegistryObject<Item> DRAGON_SCALE_LEGGINGS = ITEMS.register("dragon_scale_leggings",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_scale_leggings"))
            .humanoidArmor(DRAGON_SCALE_ARMOR_MATERIAL, ArmorType.LEGGINGS)
            .attributes(DragonScaleArmorEvents.armorAttributes(ArmorType.LEGGINGS, 10))
            .durability(1260).fireResistant())
    );
    public static final RegistryObject<Item> DRAGON_SCALE_BOOTS = ITEMS.register("dragon_scale_boots",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_scale_boots"))
            .humanoidArmor(DRAGON_SCALE_ARMOR_MATERIAL, ArmorType.BOOTS)
            .attributes(DragonScaleArmorEvents.armorAttributes(ArmorType.BOOTS, 7))
            .durability(1112).fireResistant())
    );

    // 末影块：影化粉围一圈末地石合成，末狱亘古之炉的主要材料
    public static final RegistryObject<Block> ENDER_BLOCK = BLOCKS.register("ender_block",
        () -> new Block(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("ender_block"))
            .mapColor(MapColor.COLOR_BLACK)
            .requiresCorrectToolForDrops()
            .strength(3.0F, 6.0F)
            .sound(SoundType.STONE)
        ));
    public static final RegistryObject<Item> ENDER_BLOCK_ITEM = ITEMS.register("ender_block",
        () -> new BlockItem(ENDER_BLOCK.get(), new Item.Properties().setId(ITEMS.key("ender_block"))));

    // 末狱亘古之炉：5 末影块 + 3 远古残骸围成；只认粗地狱铁 + 龙息瓶烧制龙息铁锭
    public static final RegistryObject<Block> ANCIENT_NETHER_FURNACE_BLOCK = BLOCKS.register("ancient_nether_furnace",
        () -> new AncientNetherFurnaceBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("ancient_nether_furnace"))
            .mapColor(MapColor.COLOR_BLACK)
            .requiresCorrectToolForDrops()
            .strength(6.0F, 12.0F)
            .sound(SoundType.METAL)
            .lightLevel(state -> state.getValue(AncientNetherFurnaceBlock.LIT) ? 13 : 4)
        ));
    public static final RegistryObject<Item> ANCIENT_NETHER_FURNACE_ITEM = ITEMS.register("ancient_nether_furnace",
        () -> new BlockItem(ANCIENT_NETHER_FURNACE_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("ancient_nether_furnace"))));
    public static final RegistryObject<BlockEntityType<AncientNetherFurnaceBlockEntity>> ANCIENT_NETHER_FURNACE_BE =
        BLOCK_ENTITY_TYPES.register("ancient_nether_furnace",
            () -> new BlockEntityType<>(AncientNetherFurnaceBlockEntity::new,
                Set.of(ANCIENT_NETHER_FURNACE_BLOCK.get())));
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<AncientNetherFurnaceMenu>> ANCIENT_NETHER_FURNACE_MENU =
        MENU_TYPES.register("ancient_nether_furnace",
            () -> new net.minecraft.world.inventory.MenuType<>(
                AncientNetherFurnaceMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));

    // 压缩铁块：64 个铁块在新末终端压成 1 块，熔炉煅烧 600 tick 得 1 黑铁锭
    public static final RegistryObject<Block> COMPRESSED_IRON_BLOCK = BLOCKS.register("compressed_iron_block",
        () -> new Block(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("compressed_iron_block"))
            .mapColor(MapColor.METAL)
            .requiresCorrectToolForDrops()
            .strength(12.0F, 12.0F)
        ));
    public static final RegistryObject<Item> COMPRESSED_IRON_BLOCK_ITEM = ITEMS.register("compressed_iron_block",
        () -> new BlockItem(COMPRESSED_IRON_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("compressed_iron_block"))));

    // 墨石：主世界地表极稀有石块，可挖、直接掉落自身，无挖掘等级限制
    public static final RegistryObject<Block> INK_STONE = BLOCKS.register("ink_stone",
        () -> new Block(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("ink_stone"))
            .mapColor(MapColor.COLOR_BLACK)
            .strength(2.0F, 3.0F)
        ));
    public static final RegistryObject<Item> INK_STONE_ITEM = ITEMS.register("ink_stone",
        () -> new BlockItem(INK_STONE.get(), new Item.Properties().setId(ITEMS.key("ink_stone"))));

    // ==================== 银发电机（红石器）====================
    // 贴高炉放置，读燃料槽按时长输出递减红石信号。橙红面(FACING)贴高炉，扁形口输出。
    public static final RegistryObject<Block> SILVER_GENERATOR = BLOCKS.register("silver_generator",
        () -> new SilverGeneratorBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("silver_generator"))
            .mapColor(MapColor.METAL)
            .strength(3.0F, 6.0F)
            .sound(SoundType.METAL)
            .requiresCorrectToolForDrops()
            // 供能中点亮（LIT）：像点亮的高炉一样发光
            .lightLevel(state -> state.getValue(SilverGeneratorBlock.LIT) ? 13 : 0)
        )
    );
    public static final RegistryObject<Item> SILVER_GENERATOR_ITEM = ITEMS.register("silver_generator",
        () -> new BlockItem(SILVER_GENERATOR.get(), new Item.Properties().setId(ITEMS.key("silver_generator")))
    );
    public static final RegistryObject<BlockEntityType<SilverGeneratorBlockEntity>> SILVER_GENERATOR_BE_TYPE =
        BLOCK_ENTITY_TYPES.register("silver_generator",
            () -> new BlockEntityType<>(SilverGeneratorBlockEntity::new, Set.of(SILVER_GENERATOR.get()))
        );
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<SilverGeneratorMenu>> SILVER_GENERATOR_MENU =
        MENU_TYPES.register("silver_generator",
            () -> new net.minecraft.world.inventory.MenuType<>(
                SilverGeneratorMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS)
        );

    // ==================== 石像鬼之核制银质电池（银质能量储存，供能 60 秒）====================
    // 手持右键高炉/转换器充电；放进银发电机 GUI 的 9 个电池槽位供能。
    public static final RegistryObject<Item> SILVER_BATTERY = ITEMS.register("silver_battery",
        () -> new io.github.dasylound.end_reverie.item.SilverBatteryItem(
            new Item.Properties().setId(ITEMS.key("silver_battery")).stacksTo(16),
            io.github.dasylound.end_reverie.item.SilverBatteryItem.CAPACITY_60S)
    );

    // ==================== 吸血鬼之心制银质电池（银质能量储存，供能 30 秒）====================
    public static final RegistryObject<Item> VAMPIRE_HEART_SILVER_BATTERY = ITEMS.register("vampire_heart_silver_battery",
        () -> new io.github.dasylound.end_reverie.item.SilverBatteryItem(
            new Item.Properties().setId(ITEMS.key("vampire_heart_silver_battery")).stacksTo(16),
            io.github.dasylound.end_reverie.item.SilverBatteryItem.CAPACITY_30S)
    );

    // ==================== 末影之眼制银质电池（银质能量储存，供能 45 秒）====================
    public static final RegistryObject<Item> ENDER_EYE_SILVER_BATTERY = ITEMS.register("ender_eye_silver_battery",
        () -> new io.github.dasylound.end_reverie.item.SilverBatteryItem(
            new Item.Properties().setId(ITEMS.key("ender_eye_silver_battery")).stacksTo(16),
            io.github.dasylound.end_reverie.item.SilverBatteryItem.CAPACITY_45S)
    );

    // ==================== 龙息银质信号源转换器（红石器）====================
    // 把龙息（机器被龙息云覆盖，或左侧能源槽放入龙息瓶）转化为银质能量，
    // 贴着放置的银发电机从其抽取银质能量作为燃料，续接递减的红石信号。
    public static final RegistryObject<Block> DRAGON_BREATH_SILVER_CONVERTER = BLOCKS.register("dragon_breath_silver_converter",
        () -> new DragonBreathSilverConverterBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("dragon_breath_silver_converter"))
            .mapColor(MapColor.METAL)
            .strength(3.0F, 6.0F)
            .sound(SoundType.METAL)
            .requiresCorrectToolForDrops()
        )
    );
    public static final RegistryObject<Item> DRAGON_BREATH_SILVER_CONVERTER_ITEM = ITEMS.register("dragon_breath_silver_converter",
        () -> new DragonBreathSilverConverterItem(DRAGON_BREATH_SILVER_CONVERTER.get(),
            new Item.Properties().setId(ITEMS.key("dragon_breath_silver_converter")))
    );
    public static final RegistryObject<BlockEntityType<DragonBreathSilverConverterBlockEntity>> DRAGON_BREATH_SILVER_CONVERTER_BE =
        BLOCK_ENTITY_TYPES.register("dragon_breath_silver_converter",
            () -> new BlockEntityType<>(DragonBreathSilverConverterBlockEntity::new,
                Set.of(DRAGON_BREATH_SILVER_CONVERTER.get()))
        );
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<DragonBreathSilverConverterMenu>> DRAGON_BREATH_SILVER_CONVERTER_MENU =
        MENU_TYPES.register("dragon_breath_silver_converter",
            () -> new net.minecraft.world.inventory.MenuType<>(
                DragonBreathSilverConverterMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS)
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

    // ==================== 炼狱厨子（特殊熔炉）====================
    // 套原版熔炉：输入格与燃料格锁定种类，火点燃后永不熄灭、燃料不消耗。
    // GUI 先复用原版熔炉，贴图暂用原版熔炉，等用户提供 blast_hellfurnace PNG 后替换。
    public static final RegistryObject<Block> INFERNAL_CHEF_BLOCK = BLOCKS.register("infernal_chef",
        () -> new InfernalChefBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE)
            .setId(BLOCKS.key("infernal_chef"))
        )
    );
    public static final RegistryObject<Item> INFERNAL_CHEF_ITEM = ITEMS.register("infernal_chef",
        () -> new BlockItem(INFERNAL_CHEF_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("infernal_chef")))
    );
    public static final RegistryObject<BlockEntityType<InfernalChefBlockEntity>> INFERNAL_CHEF_BE =
        BLOCK_ENTITY_TYPES.register("infernal_chef",
            () -> new BlockEntityType<>(InfernalChefBlockEntity::new, Set.of(INFERNAL_CHEF_BLOCK.get()))
        );
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<InfernalChefMenu>> INFERNAL_CHEF_MENU =
        MENU_TYPES.register("infernal_chef",
            () -> new net.minecraft.world.inventory.MenuType<>(
                InfernalChefMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS)
        );

    // ==================== 淬炼台（4 输入格 + 影化粉燃料 + 2 占位箱）====================
    public static final RegistryObject<Block> QUENCH_TABLE_BLOCK = BLOCKS.register("quench_table",
        () -> new QuenchTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SMITHING_TABLE)
            .setId(BLOCKS.key("quench_table")))
    );
    public static final RegistryObject<Item> QUENCH_TABLE_ITEM = ITEMS.register("quench_table",
        () -> new BlockItem(QUENCH_TABLE_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("quench_table")))
    );
    public static final RegistryObject<BlockEntityType<QuenchTableBlockEntity>> QUENCH_TABLE_BE =
        BLOCK_ENTITY_TYPES.register("quench_table",
            () -> new BlockEntityType<>(QuenchTableBlockEntity::new, Set.of(QUENCH_TABLE_BLOCK.get()))
        );
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<QuenchTableMenu>> QUENCH_TABLE_MENU =
        MENU_TYPES.register("quench_table",
            () -> new net.minecraft.world.inventory.MenuType<>(
                QuenchTableMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS)
        );

    // ==================== 冰雪女皇交易界面 ====================
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<IceQueenTradeMenu>> ICE_QUEEN_TRADE_MENU =
        MENU_TYPES.register("ice_queen_trade",
            () -> new net.minecraft.world.inventory.MenuType<>(
                IceQueenTradeMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS)
        );

    // ==================== 绯菌岩 / 绯菌 / 睡菌 / 幕 ====================
    // 绯菌岩：表层覆有绯菌的末地石，只替换末地石最上层
    public static final RegistryObject<Block> CRIMSON_FUNGUS_STONE_BLOCK = BLOCKS.register("crimson_fungus_stone",
        () -> new CrimsonFungusStoneBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("crimson_fungus_stone"))
            .mapColor(MapColor.COLOR_PURPLE)
            .strength(3.0F, 9.0F)
            .requiresCorrectToolForDrops())
    );
    public static final RegistryObject<Item> CRIMSON_FUNGUS_STONE_ITEM = ITEMS.register("crimson_fungus_stone",
        () -> new BlockItem(CRIMSON_FUNGUS_STONE_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("crimson_fungus_stone")))
    );
    // 厚绯菌岩：表面全覆绯菌、侧面更厚，分布在绯菌区域的内围
    public static final RegistryObject<Block> THICK_CRIMSON_FUNGUS_STONE_BLOCK = BLOCKS.register("thick_crimson_fungus_stone",
        () -> new CrimsonFungusStoneBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("thick_crimson_fungus_stone"))
            .mapColor(MapColor.COLOR_PURPLE)
            .strength(3.0F, 9.0F)
            .requiresCorrectToolForDrops())
    );
    public static final RegistryObject<Item> THICK_CRIMSON_FUNGUS_STONE_ITEM = ITEMS.register("thick_crimson_fungus_stone",
        () -> new BlockItem(THICK_CRIMSON_FUNGUS_STONE_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("thick_crimson_fungus_stone")))
    );
    // 绯菌：石头硬度，铲子适宜，带小碰撞箱，掉落自身，接触幕转为睡菌
    public static final RegistryObject<Block> CRIMSON_FUNGUS_BLOCK = BLOCKS.register("crimson_fungus",
        () -> new CrimsonFungusBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("crimson_fungus"))
            .mapColor(MapColor.COLOR_RED)
            .strength(1.5F, 6.0F)
            .randomTicks())
    );
    public static final RegistryObject<Item> CRIMSON_FUNGUS_ITEM = ITEMS.register("crimson_fungus",
        () -> new BlockItem(CRIMSON_FUNGUS_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("crimson_fungus")))
    );
    public static final RegistryObject<Block> SLEEPING_FUNGUS_BLOCK = BLOCKS.register("sleeping_fungus",
        () -> new SleepingFungusBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("sleeping_fungus"))
            .mapColor(MapColor.COLOR_BLUE)
            .strength(2.0F)
            .noCollision())
    );
    public static final RegistryObject<Item> SLEEPING_FUNGUS_ITEM = ITEMS.register("sleeping_fungus",
        () -> new BlockItem(SLEEPING_FUNGUS_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("sleeping_fungus")))
    );
    // ==================== 黑木系列 ====================
    // 黑木：暗绿色树干带少量暗红色纹路；单独一格在末地石/绯菌岩上时作为树苗
    public static final RegistryObject<Block> BLACKWOOD_LOG_BLOCK = BLOCKS.register("blackwood_log",
        () -> new BlackwoodLogBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("blackwood_log"))
            .mapColor(MapColor.COLOR_GREEN)
            .strength(3.0F)
            .sound(SoundType.WOOD)
            .randomTicks())
    );
    public static final RegistryObject<Item> BLACKWOOD_LOG_ITEM = ITEMS.register("blackwood_log",
        () -> new BlockItem(BLACKWOOD_LOG_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("blackwood_log")))
    );
    public static final RegistryObject<Block> BLACKWOOD_LEAVES_BLOCK = BLOCKS.register("blackwood_leaves",
        () -> new BlackwoodLeavesBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("blackwood_leaves"))
            .mapColor(MapColor.COLOR_PURPLE)
            .strength(3.0F)
            .sound(SoundType.GRASS)
            .noOcclusion()
            .randomTicks())
    );
    public static final RegistryObject<Item> BLACKWOOD_LEAVES_ITEM = ITEMS.register("blackwood_leaves",
        () -> new BlockItem(BLACKWOOD_LEAVES_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("blackwood_leaves")))
    );
    public static final RegistryObject<Block> BLACKWOOD_BURL_BLOCK = BLOCKS.register("blackwood_burl",
        () -> new BlackwoodBurlBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("blackwood_burl"))
            .mapColor(MapColor.COLOR_GREEN)
            .strength(3.0F)
            .sound(SoundType.WOOD))
    );
    public static final RegistryObject<Item> BLACKWOOD_BURL_ITEM = ITEMS.register("blackwood_burl",
        () -> new BlockItem(BLACKWOOD_BURL_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("blackwood_burl")))
    );
    public static final RegistryObject<Block> BLACKWOOD_PLANKS_BLOCK = BLOCKS.register("blackwood_planks",
        () -> new Block(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("blackwood_planks"))
            .mapColor(MapColor.COLOR_GREEN)
            .strength(3.0F)
            .sound(SoundType.WOOD))
    );
    public static final RegistryObject<Item> BLACKWOOD_PLANKS_ITEM = ITEMS.register("blackwood_planks",
        () -> new BlockItem(BLACKWOOD_PLANKS_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("blackwood_planks")))
    );
    public static final RegistryObject<Block> BLACKWOOD_TRAPDOOR_BLOCK = BLOCKS.register("blackwood_trapdoor",
        () -> new TrapDoorBlock(BlockSetType.SPRUCE, BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("blackwood_trapdoor"))
            .mapColor(MapColor.COLOR_GREEN)
            .strength(3.0F)
            .sound(SoundType.WOOD)
            .noOcclusion())
    );
    public static final RegistryObject<Item> BLACKWOOD_TRAPDOOR_ITEM = ITEMS.register("blackwood_trapdoor",
        () -> new BlockItem(BLACKWOOD_TRAPDOOR_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("blackwood_trapdoor")))
    );
    // 黑木锭：由黑木在砂轮加工而来（材料）
    public static final RegistryObject<Item> BLACKWOOD_INGOT = ITEMS.register("blackwood_ingot",
        () -> new Item(new Item.Properties().setId(ITEMS.key("blackwood_ingot")))
    );
    // 黑木精丸：白色小果子，可食用
    public static final RegistryObject<Item> BLACKWOOD_PILL = ITEMS.register("blackwood_pill",
        () -> new Item(new Item.Properties().setId(ITEMS.key("blackwood_pill"))
            .food(new net.minecraft.world.food.FoodProperties(4, 0.4F, false)))
    );

    // 幕：深色半透明高粘稠低重力液体，流动幕不生成幕源，桶舀不了
    public static final RegistryObject<MoFluid.Type> MO_FLUID_TYPE =
        FLUID_TYPES.register("mo", MoFluid.Type::new);
    public static final RegistryObject<MoFluid.Source> MO_SOURCE =
        FLUIDS.register("mo", MoFluid.Source::new);
    public static final RegistryObject<MoFluid.Flowing> MO_FLOWING =
        FLUIDS.register("mo_flowing", MoFluid.Flowing::new);
    public static final RegistryObject<net.minecraft.world.level.block.LiquidBlock> MO_FLUID_BLOCK =
        BLOCKS.register("mo_fluid", () -> new net.minecraft.world.level.block.LiquidBlock(MO_SOURCE,
            BlockBehaviour.Properties.of()
                .setId(BLOCKS.key("mo_fluid"))
                .liquid()
                .noCollision()
                .mapColor(MapColor.COLOR_BLACK)
                .replaceable()
                .strength(100.0F)
                .noOcclusion()));
    // 滚动幕：龙息瓶舀取静止的幕所得，球形，最多堆叠 16
    public static final RegistryObject<Item> ROLLING_MO = ITEMS.register("rolling_mo",
        () -> new RollingMoItem(new Item.Properties().setId(ITEMS.key("rolling_mo")).stacksTo(16))
    );

    // ==================== 末地石大门（高 3 宽 2，每一次右键推开 45 度）====================
    public static final RegistryObject<Block> END_STONE_GATE_BLOCK = BLOCKS.register("end_stone_gate",
        () -> new EndStoneGateBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("end_stone_gate"))
            .mapColor(MapColor.STONE)
            .strength(1.5F)
            .sound(net.minecraft.world.level.block.SoundType.STONE)
            .noOcclusion()
            .requiresCorrectToolForDrops())
    );
    public static final RegistryObject<Item> END_STONE_GATE_ITEM = ITEMS.register("end_stone_gate",
        () -> new EndStoneGateItem(END_STONE_GATE_BLOCK.get(),
            new Item.Properties().setId(ITEMS.key("end_stone_gate")))
    );
    public static final RegistryObject<BlockEntityType<EndStoneGateBlockEntity>> END_STONE_GATE_BE =
        BLOCK_ENTITY_TYPES.register("end_stone_gate",
            () -> new BlockEntityType<>(EndStoneGateBlockEntity::new, Set.of(END_STONE_GATE_BLOCK.get()))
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

    /** 界限之光·执剑之柄：武器前体，右键地面倒立插地（半格高）。 */
    public static final RegistryObject<Block> BOUNDARY_LIGHT_HILT_BLOCK = BLOCKS.register("boundary_light_hilt",
        () -> new BoundaryLightHiltBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("boundary_light_hilt")))
    );
    public static final RegistryObject<BlockEntityType<BoundaryLightHiltBlockEntity>> BOUNDARY_LIGHT_HILT_BE =
        BLOCK_ENTITY_TYPES.register("boundary_light_hilt",
            () -> new BlockEntityType<>(BoundaryLightHiltBlockEntity::new, Set.of(BOUNDARY_LIGHT_HILT_BLOCK.get()))
        );
    public static final RegistryObject<Item> BOUNDARY_LIGHT_HILT = ITEMS.register("boundary_light_hilt",
        () -> new BoundaryLightHiltItem(BOUNDARY_LIGHT_HILT_BLOCK.get(), new Item.Properties()
            .setId(ITEMS.key("boundary_light_hilt"))
            .stacksTo(1)
            .fireResistant())
    );

    /** 可放置在方块上的玻璃瓶/药水/药引/瓶装末影精灵：外观由方块实体渲染器按原物品动态绘制。 */
    public static final RegistryObject<Block> PLACED_BOTTLE_BLOCK = BLOCKS.register("placed_bottle",
        () -> new PlaceableBottleBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("placed_bottle")))
    );
    public static final RegistryObject<BlockEntityType<PlaceableBottleBlockEntity>> PLACED_BOTTLE_BE =
        BLOCK_ENTITY_TYPES.register("placed_bottle",
            () -> new BlockEntityType<>(PlaceableBottleBlockEntity::new, Set.of(PLACED_BOTTLE_BLOCK.get()))
        );

    /** 界限之光：短刃剑，攻击 +10（总 11）、攻速中、耐久 753、近战距离短，右键蓄力发射横扫火焰。 */
    public static final RegistryObject<Item> BOUNDARY_LIGHT = ITEMS.register("boundary_light",
        () -> new BoundaryLightItem(new Item.Properties()
            .setId(ITEMS.key("boundary_light"))
            .fireResistant()
            .component(DataComponents.SWING_ANIMATION, new SwingAnimation(SwingAnimationType.STAB, 6))
            .sword(ToolMaterial.DIAMOND, 10.0F, -2.4F)
            .durability(753)
            .attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                    new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 10.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                    new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ENTITY_INTERACTION_RANGE,
                    new AttributeModifier(id("boundary_light_range"), -1.0, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND)
                .build())
        )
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

    // ==================== 海怪图洛美罗·德拉希·霍路波东（10 倍放大建模、700 格间隔、仅远海）====================
    public static final RegistryObject<EntityType<TulomeroEntity>> TULOMERO =
        ENTITY_TYPES.register("tulomero",
            () -> EntityType.Builder.<TulomeroEntity>of(TulomeroEntity::new, MobCategory.MONSTER)
                .sized(16.0F, 22.0F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("tulomero")))
        );
    public static final RegistryObject<Item> TULOMERO_SPAWN_EGG = ITEMS.register("tulomero_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("tulomero_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(TULOMERO.get(), new CompoundTag())))
    );
    /** 图洛美罗喷出的有毒墨汁弹（参考龙息） */
    public static final RegistryObject<EntityType<TulomeroInkEntity>> TULOMERO_INK =
        ENTITY_TYPES.register("tulomero_ink",
            () -> EntityType.Builder.<TulomeroInkEntity>of(TulomeroInkEntity::new, MobCategory.MISC)
                .sized(1.2F, 1.2F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("tulomero_ink")))
        );

    // ==================== 狂暴末影人（原版骨架 + 红眼 + 常驻张嘴）====================
    public static final RegistryObject<EntityType<FrenziedEnderManEntity>> FRENZIED_ENDERMAN =
        ENTITY_TYPES.register("frenzied_enderman",
            () -> EntityType.Builder.<FrenziedEnderManEntity>of(FrenziedEnderManEntity::new, MobCategory.MONSTER)
                .sized(0.6F, 2.9F)
                .eyeHeight(2.55F)
                .clientTrackingRange(8)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("frenzied_enderman")))
        );
    public static final RegistryObject<Item> FRENZIED_ENDERMAN_SPAWN_EGG = ITEMS.register("frenzied_enderman_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("frenzied_enderman_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(FRENZIED_ENDERMAN.get(), new CompoundTag())))
    );

    // ==================== 末影守门人（四格高 Boss）与末地钥匙物品 ====================
    public static final RegistryObject<EntityType<EndPortalGuardianEntity>> END_PORTAL_GUARDIAN =
        ENTITY_TYPES.register("end_portal_guardian",
            () -> EntityType.Builder.<EndPortalGuardianEntity>of(EndPortalGuardianEntity::new, MobCategory.MONSTER)
                // 模型视觉仍为 4 格高；受击框收紧至 1.0×3.4，防止卡两格蹭刀无伤
                .sized(1.0F, 3.4F)
                .clientTrackingRange(16)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("end_portal_guardian")))
        );
    public static final RegistryObject<Item> END_PORTAL_GUARDIAN_SPAWN_EGG = ITEMS.register("end_portal_guardian_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("end_portal_guardian_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(END_PORTAL_GUARDIAN.get(), new CompoundTag())))
    );

    // ==================== 末影守卫（末影龙出场随行，300 血黑红重甲） ====================
    public static final RegistryObject<EntityType<EnderGuardianEntity>> END_GUARDIAN =
        ENTITY_TYPES.register("end_guardian",
            () -> EntityType.Builder.<EnderGuardianEntity>of(EnderGuardianEntity::new, MobCategory.MONSTER)
                .sized(1.4F, 5.0F)
                .clientTrackingRange(32)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("end_guardian")))
        );
    /** Boss 掉落物：与南瓜头合成空灵南瓜头 */
    public static final RegistryObject<Item> RED_ENDER_EYE = ITEMS.register("red_ender_eye",
        () -> new Item(new Item.Properties().setId(ITEMS.key("red_ender_eye")))
    );
    /** 有 asset_id 才走 HumanoidArmorLayer，戴上是 3D 头盔而不是贴在头上的图片 */
    public static final ResourceKey<EquipmentAsset> ETHEREAL_PUMPKIN_EQUIPMENT_ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, id("ethereal_pumpkin"));

    /**
     * 空灵南瓜头：头盔槽可穿戴，带 equipment asset（3D 头盔层），
     * 不带 camera_overlay（不遮挡视野），不带属性修饰（0 护甲），
     * 并加入 minecraft:gaze_disguise_equipment 标签让末影人不敌视。
     */
    public static final RegistryObject<Item> ETHEREAL_PUMPKIN = ITEMS.register("ethereal_pumpkin",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ethereal_pumpkin"))
            .component(DataComponents.EQUIPPABLE,
                Equippable.builder(EquipmentSlot.HEAD)
                    .setAsset(ETHEREAL_PUMPKIN_EQUIPMENT_ASSET)
                    .setSwappable(false).build()))
    );
    // ==================== 海龙欧格娜·古希法路莎（4 倍体积建模、2000 格间隔）====================
    public static final RegistryObject<EntityType<OgnaEntity>> OGNA =
        ENTITY_TYPES.register("ogna",
            () -> EntityType.Builder.<OgnaEntity>of(OgnaEntity::new, MobCategory.MONSTER)
                // 模型主体位于脚底上方 +4.1~+43 格、水平前后约 ±15.6 格、侧向约 -1.45~+3.45 格；
                // 碰撞箱需覆盖躯干全高与核心宽度，防止玩家贴近时钻进模型内部看到黑影/内壁。
                // 模型横向加宽 1.4 倍后，宽度同步由 16 放宽到 22，高度不变。
                .sized(22.0F, 44.0F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("ogna")))
        );
    public static final RegistryObject<Item> OGNA_SPAWN_EGG = ITEMS.register("ogna_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("ogna_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(OGNA.get(), new CompoundTag())))
    );
    /** 海龙掉落材料：海龙鳞片 */
    public static final RegistryObject<Item> OGNA_SCALE = ITEMS.register("ogna_scale",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ogna_scale")))
    );
    /** 海龙掉落材料：欧格娜之角 */
    public static final RegistryObject<Item> OGNA_HORN = ITEMS.register("ogna_horn",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ogna_horn")))
    );
    /** 海洋药引：海龙鳞片 + 欧格娜之角 + 影化粉合成，放入酿造台与粗制药水炼成海洋药水 */
    public static final RegistryObject<Item> OCEAN_BREW_BASE = ITEMS.register("ocean_brew_base",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ocean_brew_base")))
    );
    /** 海龙毒水炮投射物的渲染物品（蓝色水面球，仅供投掷物外观使用） */
    public static final RegistryObject<Item> OGNA_WATER_CANNON_ITEM = ITEMS.register("ogna_water_cannon",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ogna_water_cannon")))
    );
    /** 海怪图洛美罗掉落材料：图洛美罗之眼（追加在末尾，避免已有物品 ID 变动） */
    public static final RegistryObject<Item> TULOMERO_EYE = ITEMS.register("tulomero_eye",
        () -> new Item(new Item.Properties().setId(ITEMS.key("tulomero_eye")))
    );
    /** 海怪图洛美罗掉落材料：海怪墨囊 */
    public static final RegistryObject<Item> KRAKEN_INK_SAC = ITEMS.register("kraken_ink_sac",
        () -> new Item(new Item.Properties().setId(ITEMS.key("kraken_ink_sac")))
    );
    /** 海龙掉落材料：龙筋 */
    public static final RegistryObject<Item> DRAGON_SINEW = ITEMS.register("dragon_sinew",
        () -> new Item(new Item.Properties().setId(ITEMS.key("dragon_sinew")))
    );
    /** 海龙掉落材料：古希法路莎之齿 */
    public static final RegistryObject<Item> GUSHIFARUSHA_TOOTH = ITEMS.register("gushifarusha_tooth",
        () -> new Item(new Item.Properties().setId(ITEMS.key("gushifarusha_tooth")))
    );
    /** 根源药引：图洛美罗之眼 + 荧石粉 + 末影之眼合成，与粗制药水酿成根源药水 */
    public static final RegistryObject<Item> ROOT_BREW_BASE = ITEMS.register("root_brew_base",
        () -> new Item(new Item.Properties().setId(ITEMS.key("root_brew_base")))
    );
    /** 海龙吐出的有毒水炮（放大 12 倍雪球，即 4 倍基础上再 ×3） */
    public static final RegistryObject<EntityType<OgnaWaterCannon>> OGNA_WATER_CANNON =
        ENTITY_TYPES.register("ogna_water_cannon",
            () -> EntityType.Builder.<OgnaWaterCannon>of(OgnaWaterCannon::new, MobCategory.MISC)
                .sized(1.0F, 1.0F)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("ogna_water_cannon")))
        );

    // ==================== 末影精灵（生命30/速度1/护甲0/击退抗性0，亲和末影人、怕玩家、玻璃瓶可捕捉）====================
    public static final RegistryObject<EntityType<EnderSpriteEntity>> ENDER_SPRITE =
        ENTITY_TYPES.register("ender_sprite",
            () -> EntityType.Builder.<EnderSpriteEntity>of(EnderSpriteEntity::new, MobCategory.CREATURE)
                .sized(0.6F, 1.0F)
                .eyeHeight(0.8F)
                .clientTrackingRange(8)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("ender_sprite")))
        );
    public static final RegistryObject<Item> ENDER_SPRITE_SPAWN_EGG = ITEMS.register("ender_sprite_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("ender_sprite_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(ENDER_SPRITE.get(), new CompoundTag())))
    );
    /** 瓶装末影精灵：玻璃瓶捕捉末影精灵所得，右键可再放出 */
    public static final RegistryObject<Item> BOTTLED_ENDER_SPRITE = ITEMS.register("bottled_ender_sprite",
        () -> new BottledEnderSpriteItem(new Item.Properties()
            .setId(ITEMS.key("bottled_ender_sprite"))
            .stacksTo(16))
    );

    // ==================== 多姆卡利虫（生命200/攻击12/速度0.6/护甲3/击退0.8/追踪80，可宝石驯服）====================
    public static final RegistryObject<EntityType<DomkaliWormEntity>> DOMKALI_WORM =
        ENTITY_TYPES.register("domkali_worm",
            () -> EntityType.Builder.<DomkaliWormEntity>of(DomkaliWormEntity::new, MobCategory.MONSTER)
                .sized(1.5F, 3.375F)
                .eyeHeight(2.8F)
                .clientTrackingRange(10)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("domkali_worm")))
        );
    public static final RegistryObject<Item> DOMKALI_WORM_SPAWN_EGG = ITEMS.register("domkali_worm_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("domkali_worm_spawn_egg"))
            .component(DataComponents.ENTITY_DATA, domkaliEggData(DomkaliWormEntity.VARIANT_NORMAL)))
    );
    /** 绿色（沼泽型）多姆卡利虫刷怪蛋：无论放在什么群系都生成绿色表皮版 */
    public static final RegistryObject<Item> DOMKALI_WORM_SPAWN_EGG_GREEN = ITEMS.register("domkali_worm_spawn_egg_green",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("domkali_worm_spawn_egg_green"))
            .component(DataComponents.ENTITY_DATA, domkaliEggData(DomkaliWormEntity.VARIANT_SWAMP)))
    );
    private static TypedEntityData<net.minecraft.world.entity.EntityType<?>> domkaliEggData(int variant) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Variant", variant);
        return TypedEntityData.of(DOMKALI_WORM.get(), tag);
    }

    /** 多姆卡利之杖：对空气/方块右键召唤已驯服的虫到身边破土而出；潜行右键收回地下 */
    public static final RegistryObject<Item> DOMKALI_STAFF = ITEMS.register("domkali_staff",
        () -> new DomkaliStaffItem(new Item.Properties()
            .setId(ITEMS.key("domkali_staff"))
            .stacksTo(1))
    );

    // ==================== 冰雪女皇（100血/50攻/0.4速/0.3攻速/100追踪/12甲/0击退，中立；生成于冰雪宫殿王座前，可交易）====================
    public static final RegistryObject<EntityType<IceQueenEntity>> ICE_QUEEN =
        ENTITY_TYPES.register("ice_queen",
            () -> EntityType.Builder.<IceQueenEntity>of(IceQueenEntity::new, MobCategory.CREATURE)
                .sized(0.9F, 2.8F)
                .eyeHeight(2.3F)
                .clientTrackingRange(10)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("ice_queen")))
        );
    public static final RegistryObject<Item> ICE_QUEEN_SPAWN_EGG = ITEMS.register("ice_queen_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("ice_queen_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(ICE_QUEEN.get(), new CompoundTag())))
    );

    // ==================== 绝望冰雕（冰原敌对生物，铁傀儡式攻击；180 血 / 12 攻 / 0.4 速 / 0.5 攻速 / 80 追踪 / 5 甲 / 2 击退抗性）====================
    public static final RegistryObject<EntityType<DespairIceSculptureEntity>> DESPAIR_ICE_SCULPTURE =
        ENTITY_TYPES.register("despair_ice_sculpture",
            () -> EntityType.Builder.<DespairIceSculptureEntity>of(DespairIceSculptureEntity::new, MobCategory.MONSTER)
                .sized(1.4F, 2.0F)
                .eyeHeight(1.7F)
                .clientTrackingRange(10)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("despair_ice_sculpture")))
        );
    public static final RegistryObject<Item> DESPAIR_ICE_SCULPTURE_SPAWN_EGG = ITEMS.register("despair_ice_sculpture_spawn_egg",
        () -> new SpawnEggItem(new Item.Properties()
            .setId(ITEMS.key("despair_ice_sculpture_spawn_egg"))
            .component(DataComponents.ENTITY_DATA,
                TypedEntityData.of(DESPAIR_ICE_SCULPTURE.get(), new CompoundTag())))
    );

    // ==================== 冰雪宫殿灯具、冰弹与冰原皇冠 ====================
    /** 冰晶吊灯：宫殿穹顶中央的装饰光源，亮度 15，无碰撞 */
    public static final RegistryObject<Block> ICE_CHANDELIER = BLOCKS.register("ice_chandelier",
        () -> new IceChandelierBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("ice_chandelier"))
            .mapColor(MapColor.ICE)
            .noCollision()
            .noOcclusion()
            .strength(0.5F)
            .sound(SoundType.GLASS)
            .lightLevel(state -> 15)
            .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
        )
    );
    public static final RegistryObject<Item> ICE_CHANDELIER_ITEM = ITEMS.register("ice_chandelier",
        () -> new BlockItem(ICE_CHANDELIER.get(), new Item.Properties().setId(ITEMS.key("ice_chandelier")))
    );
    /** 冰晶壁灯：宫殿内墙的装饰光源（FACING 为灯面朝向），亮度 15，无碰撞 */
    public static final RegistryObject<Block> ICE_WALL_LAMP = BLOCKS.register("ice_wall_lamp",
        () -> new IceWallLampBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("ice_wall_lamp"))
            .mapColor(MapColor.ICE)
            .noCollision()
            .noOcclusion()
            .strength(0.5F)
            .sound(SoundType.GLASS)
            .lightLevel(state -> 15)
            .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
        )
    );
    public static final RegistryObject<Item> ICE_WALL_LAMP_ITEM = ITEMS.register("ice_wall_lamp",
        () -> new BlockItem(ICE_WALL_LAMP.get(), new Item.Properties().setId(ITEMS.key("ice_wall_lamp")))
    );
    /** 永冻冰：冰雪城堡专用冰方块，外观与物理性质同原版冰但永远不会自然融化 */
    public static final RegistryObject<Block> CASTLE_ICE = BLOCKS.register("castle_ice",
        () -> new CastleIceBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ICE)
            .setId(BLOCKS.key("castle_ice")))
    );
    public static final RegistryObject<Item> CASTLE_ICE_ITEM = ITEMS.register("castle_ice",
        () -> new BlockItem(CASTLE_ICE.get(), new Item.Properties().setId(ITEMS.key("castle_ice")))
    );
    /**
     * 含冰原之心的冰：自然生成在冰刺/冰山/冰堆内部（每块冰 1/1000 概率），
     * 必须用钻石镐或更高级别的镐挖掘才会掉落冰原之心。
     */
    public static final RegistryObject<Block> HEART_ICE = BLOCKS.register("heart_ice",
        () -> new HeartIceBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ICE)
            .setId(BLOCKS.key("heart_ice"))
            .requiresCorrectToolForDrops()
            .lightLevel(state -> 7))
    );
    public static final RegistryObject<Item> HEART_ICE_ITEM = ITEMS.register("heart_ice",
        () -> new BlockItem(HEART_ICE.get(), new Item.Properties().setId(ITEMS.key("heart_ice")))
    );
    /** 冰弹：冰雪女皇第二式弹射物的渲染物品（不进创造栏） */
    public static final RegistryObject<Item> ICE_BOLT = ITEMS.register("ice_bolt",
        () -> new Item(new Item.Properties().setId(ITEMS.key("ice_bolt")))
    );
    /** 冰弹实体：冰雪女皇周身发射的冰晶抛射物 */
    public static final RegistryObject<EntityType<IceBoltEntity>> ICE_BOLT_ENTITY =
        ENTITY_TYPES.register("ice_bolt",
            () -> EntityType.Builder.<IceBoltEntity>of(IceBoltEntity::new, MobCategory.MISC)
                .sized(0.3F, 0.3F)
                .clientTrackingRange(4)
                .updateInterval(10)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("ice_bolt")))
        );
    /**
     * 「恸哭吧，霜天中的小世界。」：冰系技能武器。
     * 右键向前方释放冰锥（空手攻击力 ×8）；按住 1.5 秒蓄力冻结周围 70 格；
     * 左键锁定敌人并在其头顶降下雪方块（每块 ×4）。周围 70 格内冰/蓝冰足够多时全面强化。
     */
    public static final RegistryObject<Item> WEEPING_FROST = ITEMS.register("weeping_frost",
        () -> new WeepingFrostItem(new Item.Properties()
            .setId(ITEMS.key("weeping_frost"))
            .sword(ToolMaterial.DIAMOND, 3.0F, -2.4F)
            .durability(1200)
            .fireResistant())
    );
    /**
     * 「于寒冬时至死不渝守护雪国的胜利之剑」（简称雪国胜利之剑）：
     * 右键冰蓝光炮（半径 0.5 格、破方块、(基础攻击力+1)×10）；左键切换浮空剑灵实体，
     * 自动锁定准星方向敌人，右键令其飞掠横扫，并每 5 秒自动格挡一次来袭攻击。
     */
    public static final RegistryObject<Item> SNOWLAND_VICTORY_SWORD = ITEMS.register("snowland_victory_sword",
        () -> new SnowlandVictorySwordItem(new Item.Properties()
            .setId(ITEMS.key("snowland_victory_sword"))
            .sword(ToolMaterial.DIAMOND, 3.0F, -2.4F)
            .durability(1600)
            .fireResistant())
    );
    /** 插在冰原最高方块上的雪国胜利之剑（世界生成；满足条件右键拔取） */
    public static final RegistryObject<Block> SNOWLAND_VICTORY_SWORD_SHRINE = BLOCKS.register("snowland_victory_sword_shrine",
        () -> new SnowlandVictoryShrineBlock(BlockBehaviour.Properties.of()
            .setId(BLOCKS.key("snowland_victory_sword_shrine"))
            .mapColor(MapColor.ICE)
            .strength(-1.0F, 3600000.0F)
            .noCollision()
            .noOcclusion()
            .lightLevel(state -> 7)
            .sound(SoundType.GLASS))
    );
    public static final RegistryObject<BlockEntityType<SnowlandVictoryShrineBlockEntity>> SNOWLAND_VICTORY_SWORD_SHRINE_BE =
        BLOCK_ENTITY_TYPES.register("snowland_victory_sword_shrine",
            () -> new BlockEntityType<>(SnowlandVictoryShrineBlockEntity::new,
                Set.of(SNOWLAND_VICTORY_SWORD_SHRINE.get()))
        );
    /** 神龛方块的物品形式（仅用于创造栏/指令放置测试，正常玩法靠世界生成与右键拔剑获得剑） */
    public static final RegistryObject<Item> SNOWLAND_VICTORY_SWORD_SHRINE_ITEM = ITEMS.register("snowland_victory_sword_shrine",
        () -> new BlockItem(SNOWLAND_VICTORY_SWORD_SHRINE.get(), new Item.Properties()
            .setId(ITEMS.key("snowland_victory_sword_shrine")))
    );
    /** 代行者之剑：可叠加 3 把，右键仿三叉戟投掷一把可拾回的飞剑 */
    public static final RegistryObject<Item> EXECUTOR_SWORD = ITEMS.register("executor_sword",
        () -> new io.github.dasylound.end_reverie.item.ExecutorSwordItem(new Item.Properties()
            .setId(ITEMS.key("executor_sword")))
    );
    /** 灾厄之子护符：项链类饰品，放入背包界面的饰品槽；佩戴且空手时左/右键释放横向/纵向斩击 */
    public static final RegistryObject<Item> CALAMITY_CHILD_AMULET = ITEMS.register("calamity_child_amulet",
        () -> new io.github.dasylound.end_reverie.item.CalamityChildAmuletItem(new Item.Properties()
            .setId(ITEMS.key("calamity_child_amulet")))
    );
    public static final RegistryObject<EntityType<ExecutorSwordProjectile>> EXECUTOR_SWORD_PROJECTILE =
        ENTITY_TYPES.register("executor_sword_projectile",
            () -> EntityType.Builder.<ExecutorSwordProjectile>of(ExecutorSwordProjectile::new, MobCategory.MISC)
                .sized(0.5F, 0.5F)
                .clientTrackingRange(64)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("executor_sword_projectile")))
        );

    /** 雪国胜利之剑的剑灵实体（浮空、无敌、自动锁定与格挡） */
    public static final RegistryObject<EntityType<SnowlandVictorySwordEntity>> SNOWLAND_VICTORY_SWORD_ENTITY =
        ENTITY_TYPES.register("snowland_victory_sword", () -> EntityType.Builder
            .<SnowlandVictorySwordEntity>of(SnowlandVictorySwordEntity::new, MobCategory.MISC)
            .sized(0.6F, 0.6F)
            .clientTrackingRange(8)
            .updateInterval(1)
            .build(ResourceKey.create(Registries.ENTITY_TYPE, id("snowland_victory_sword")))
        );
    /** 左键技能生成的下落雪方块实体 */
    public static final RegistryObject<EntityType<SnowCrushEntity>> SNOW_CRUSH =
        ENTITY_TYPES.register("snow_crush",
            () -> EntityType.Builder.<SnowCrushEntity>of(SnowCrushEntity::new, MobCategory.MISC)
                .sized(0.85F, 0.85F)
                .clientTrackingRange(4)
                .updateInterval(2)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("snow_crush")))
        );
    /** 冰原皇冠修复材料：冰原之心 */
    public static final TagKey<Item> ICE_CROWN_REPAIR =
        TagKey.create(Registries.ITEM, id("ice_crown_repair"));
    public static final ResourceKey<EquipmentAsset> ICE_CROWN_EQUIPMENT_ASSET =
        ResourceKey.create(EquipmentAssets.ROOT_ID, id("ice_crown"));
    /** 冰原皇冠盔甲材料：头盔护甲 4、附魔亲和 18、钻石装备音效、冰原之心修复（另设不可破坏） */
    public static final ArmorMaterial ICE_CROWN_ARMOR_MATERIAL = new ArmorMaterial(
        37,
        Map.of(
            ArmorType.HELMET, 4,
            ArmorType.BODY, 4
        ),
        18,
        SoundEvents.ARMOR_EQUIP_DIAMOND,
        0.0F,
        0.0F,
        ICE_CROWN_REPAIR,
        ICE_CROWN_EQUIPMENT_ASSET
    );
    /**
     * 冰原皇冠：击败冰雪女皇必定掉落。头部装备后 +4 护甲、免疫寒冷，并可潜行 + 空手右键召唤暴风雪。
     * 不可破坏（UNBREAKABLE），避免这件唯一性装备被消耗。
     */
    public static final RegistryObject<Item> ICE_CROWN = ITEMS.register("ice_crown",
        () -> new IceCrownItem(new Item.Properties()
            .setId(ITEMS.key("ice_crown"))
            .stacksTo(1)
            .humanoidArmor(ICE_CROWN_ARMOR_MATERIAL, ArmorType.HELMET)
            .component(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE))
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

    // 新末：其他（不好归类的杂项），图标用重实木
    public static final RegistryObject<CreativeModeTab> END_REVERIE_TAB = CREATIVE_MODE_TABS.register("end_reverie_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.end_reverie.tab"))
            .icon(() -> iconOf(DENSE_TIMBER_ITEM))
            .displayItems((parameters, output) -> {
                acceptItem(output, MAGIC_ORB);
                acceptItem(output, OGNA_WATER_CANNON_ITEM);
            }).build());

    // 新末基石：材料与药引专用栏，图标用未知合金
    public static final RegistryObject<CreativeModeTab> END_REVERIE_STONE_TAB = CREATIVE_MODE_TABS.register("end_reverie_stone_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.end_reverie.stone_tab"))
            .icon(() -> iconOf(UNKNOWN_ALLOY))
            .displayItems((parameters, output) -> {
                // 药引
                acceptItem(output, MIGHTY_BREW_BASE);
                acceptItem(output, OCEAN_BREW_BASE);
                acceptItem(output, ROOT_BREW_BASE);
                // 银与金属链
                acceptItem(output, RAW_SILVER);
                acceptItem(output, SILVER_INGOT);
                acceptItem(output, SILVER_BLOCK_ITEM);
                acceptItem(output, SILVER_WIRE);
                acceptItem(output, SILVER_POWDER);
                acceptItem(output, SILVER_BONE);
                acceptItem(output, BLACK_IRON_INGOT);
                acceptItem(output, RAW_NETHER_IRON);
                acceptItem(output, DRAGON_BREATH_IRON_INGOT);
                acceptItem(output, RAW_DRAGON_SCALE_INGOT);
                acceptItem(output, DRAGON_SCALE_INGOT);
                acceptItem(output, COMPRESSED_IRON_BLOCK_ITEM);
                acceptItem(output, UNKNOWN_ALLOY);
                acceptItem(output, SHAN_DAI_QING);
                acceptItem(output, BAILING_ALLOY);
                acceptItem(output, TRANSCENDENCE_TEMPLATE);
                // 宝石与晶体
                acceptItem(output, SAPPHIRE);
                acceptItem(output, TOPAZ);
                acceptItem(output, GARNET);
                acceptItem(output, BLACK_TOURMALINE);
                acceptItem(output, MOONSTONE);
                acceptItem(output, STONE_CRYSTAL);
                acceptItem(output, CRYSTAL_SHADOW_TEAR);
                acceptItem(output, INK_STONE_ITEM);
                acceptItem(output, WHITE_STONE);
                acceptItem(output, YIN_YANG_JADE);
                acceptItem(output, MOJUN_BLADE);
                // 通用材料
                acceptItem(output, DECAYED_WOOD);
                acceptItem(output, ENDER_POWDER);
                acceptItem(output, SHADOW_POWDER);
                acceptItem(output, OBSIDIAN_TEAR);
                acceptItem(output, LIVING_MARROW_HANDLE);
                acceptItem(output, WHITE_SCABBARD);
                acceptItem(output, ARTIFACT_HANDLE);
                acceptItem(output, RED_ENDER_EYE);
                acceptItem(output, ETHEREAL_PUMPKIN);
                // 生物掉落材料
                acceptItem(output, VAMPIRE_HEART);
                acceptItem(output, CAIN_TABLET);
                acceptItem(output, BLOOD_SEALED_EYES);
                acceptItem(output, AZURE_EYES);
                acceptItem(output, WILD_CLAWS);
                acceptItem(output, WEREWOLF_FUR);
                acceptItem(output, GARGOYLE_CORE);
                acceptItem(output, GARGOYLE_HORN);
                acceptItem(output, OGNA_SCALE);
                acceptItem(output, OGNA_HORN);
                acceptItem(output, TULOMERO_EYE);
                acceptItem(output, KRAKEN_INK_SAC);
                acceptItem(output, DRAGON_SINEW);
                acceptItem(output, GUSHIFARUSHA_TOOTH);
                acceptItem(output, MIGHTY_TENTACLE);
                // 末影龙掉落材料
                acceptItem(output, DRAGON_BONE);
                acceptItem(output, TWISTED_DRAGON_HEART);
                acceptItem(output, SHADOW_FRENZY_SCALE);
            }).build());

    // 新末模块：功能方块专用栏，图标用新末终端
    public static final RegistryObject<CreativeModeTab> END_REVERIE_MODULE_TAB = CREATIVE_MODE_TABS.register("end_reverie_module_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.end_reverie.module_tab"))
            .icon(() -> iconOf(REVERIE_TERMINAL_ITEM))
            .displayItems((parameters, output) -> {
                acceptItem(output, REVERIE_TERMINAL_ITEM);
                acceptItem(output, INFERNAL_CHEF_ITEM);
                acceptItem(output, ANCIENT_NETHER_FURNACE_ITEM);
                acceptItem(output, ENDER_BLOCK_ITEM);
                acceptItem(output, QUENCH_TABLE_ITEM);
                acceptItem(output, MORTAR_ITEM);
                acceptItem(output, SILVER_GENERATOR_ITEM);
                acceptItem(output, SILVER_BATTERY);
                acceptItem(output, VAMPIRE_HEART_SILVER_BATTERY);
                acceptItem(output, ENDER_EYE_SILVER_BATTERY);
                acceptItem(output, DRAGON_BREATH_SILVER_CONVERTER_ITEM);
                acceptItem(output, REDSTONE_BLOCKER_ITEM);
                acceptItem(output, END_STONE_GATE_ITEM);
            }).build());

    // 新末神匠：武器、工具、护甲与药水专用栏，图标用使徒之剑
    public static final RegistryObject<CreativeModeTab> END_REVERIE_FORGE_TAB = CREATIVE_MODE_TABS.register("end_reverie_forge_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.end_reverie.forge_tab"))
            .icon(() -> iconOf(SWORD_OF_APOSTLES))
            .displayItems((parameters, output) -> {
                // 武器与特殊道具
                acceptItem(output, SWORD_OF_APOSTLES);
                acceptItem(output, PUNISHING_AXE);
                acceptItem(output, FRAIL_CRYSTAL_GRASP);
                acceptItem(output, TEMPERED_CRYSTAL);
                acceptItem(output, BOUNDARY_LIGHT_HILT);
                acceptItem(output, BOUNDARY_LIGHT);
                acceptItem(output, WEEPING_FROST);
                acceptItem(output, SNOWLAND_VICTORY_SWORD);
                acceptItem(output, SNOWLAND_VICTORY_SWORD_SHRINE_ITEM);
                acceptItem(output, EXECUTOR_SWORD);
                // 这两个是本分支新增的物品：连到没有它们的服务器时客户端注册表会按服务端快照覆盖，
                // 注册对象变为 not present，这里必须先判存在再取，否则打开创造栏会崩。
                acceptItem(output, CALAMITY_CHILD_AMULET);
                acceptItem(output, VIOLET_SURGE);
                acceptItem(output, IRON_WILL);
                acceptItem(output, MOJUN);
                acceptItem(output, SILVER_SPEAR);
                acceptItem(output, SILVER_CROSS);
                acceptItem(output, ABYSSAL_HEAVY_BOW);
                acceptItem(output, PARRY_HALBERD);
                acceptItem(output, END_SHURIKEN);
                acceptItem(output, SOUL_RETURN_ENDER_PEARL);
                acceptItem(output, MOON_PALACE_BOW);
                // 银工具
                acceptItem(output, SILVER_SWORD);
                acceptItem(output, SILVER_AXE);
                acceptItem(output, SILVER_PICKAXE);
                acceptItem(output, SILVER_SHOVEL);
                acceptItem(output, SILVER_HOE);
                acceptItem(output, VAMPIRE_HEART);
                acceptItem(output, CAIN_TABLET);
                acceptItem(output, BLOOD_SEALED_EYES);
                acceptItem(output, AZURE_EYES);
                acceptItem(output, AZURE_LIFE_POTION);
                acceptItem(output, WILD_CLAWS);
                acceptItem(output, WEREWOLF_FUR);
                acceptItem(output, GARGOYLE_CORE);
                acceptItem(output, GARGOYLE_HORN);
                acceptItem(output, ICE_HEART);
                acceptItem(output, FROST_HORN);
                acceptItem(output, OGNA_SCALE);
                acceptItem(output, OGNA_HORN);
                acceptItem(output, DRAGON_SINEW);
                acceptItem(output, GUSHIFARUSHA_TOOTH);
                acceptItem(output, TULOMERO_EYE);
                acceptItem(output, KRAKEN_INK_SAC);
                acceptItem(output, MIGHTY_BREW_BASE);
                // 怪力药水与药引相邻，便于查找
                acceptPotion(output, MIGHTY_POTION);
                acceptItem(output, OCEAN_BREW_BASE);
                // 海洋药水与药引相邻，便于查找
                acceptPotion(output, OCEAN_POTION);
                acceptItem(output, ROOT_BREW_BASE);
                acceptPotion(output, ROOT_POTION);
                // 护甲
                acceptItem(output, SILVER_HELMET);
                acceptItem(output, SILVER_CHESTPLATE);
                acceptItem(output, SILVER_LEGGINGS);
                acceptItem(output, SILVER_BOOTS);
                acceptItem(output, BAILING_HELMET);
                acceptItem(output, BAILING_CHESTPLATE);
                acceptItem(output, BAILING_LEGGINGS);
                acceptItem(output, BAILING_BOOTS);
                output.accept(Items.HEAVY_CORE);
                acceptItem(output, HEAVY_HELMET);
                acceptItem(output, HEAVY_CHESTPLATE);
                acceptItem(output, HEAVY_LEGGINGS);
                acceptItem(output, HEAVY_BOOTS);
                // 冰原皇冠（免疫冻伤）
                acceptItem(output, ICE_CROWN);
                // 渊海重弓、弹反长钺
                acceptItem(output, ABYSSAL_HEAVY_BOW);
                acceptItem(output, PARRY_HALBERD);
                // 末影手里剑、蟾宫望月夺云（暂不可合成）
                acceptItem(output, END_SHURIKEN);
                acceptItem(output, MOON_PALACE_BOW);
                // 葬枯枝爪
                acceptItem(output, WITHERED_BRANCH_CLAW);
                // 终焉龙晶 & 格式化终焉龙晶（创造栏专属，生存不可获取）
                acceptItem(output, END_DRAGON_CRYSTAL);
                acceptItem(output, FORMATTED_END_DRAGON_CRYSTAL);
                // 终焉末地权杖
                acceptItem(output, ENDMAN_STAFF);
                // 龙息剑与龙息鳞刃·孪生恐惧
                acceptItem(output, DRAGON_BREATH_SWORD);
                acceptItem(output, DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR);
                // 龙炎·终末赭霆裁世与破损的裁世之刃
                // 创造栏直接给出绑定两颗终焉龙晶的满状态，避免裸物品无龙晶导致机制全哑
                if (FINAL_OCHRE_THUNDER_BLADE.isPresent()) {
                    output.accept(io.github.dasylound.end_reverie.item.FinalOchreThunderBladeItem.createFull());
                }
                acceptItem(output, BROKEN_FINAL_OCHRE_THUNDER_BLADE);
                // 格式化裁世之刃（创造武器）
                acceptItem(output, FORMATTED_CLEAVE_BLADE);
                // 龙息模板与龙息合金装
                acceptItem(output, DRAGON_BREATH_TEMPLATE);
                acceptItem(output, DRAGON_BREATH_HELMET);
                acceptItem(output, DRAGON_BREATH_CHESTPLATE);
                acceptItem(output, DRAGON_BREATH_LEGGINGS);
                acceptItem(output, DRAGON_BREATH_BOOTS);
                // 龙鳞合金装
                acceptItem(output, DRAGON_SCALE_HELMET);
                acceptItem(output, DRAGON_SCALE_CHESTPLATE);
                acceptItem(output, DRAGON_SCALE_LEGGINGS);
                acceptItem(output, DRAGON_SCALE_BOOTS);
                // 药水
                acceptItem(output, AZURE_LIFE_POTION);
                acceptItem(output, BOTTLED_ENDER_SPRITE);
                acceptPotion(output, MIGHTY_POTION);
                acceptPotion(output, OCEAN_POTION);
                acceptPotion(output, ROOT_POTION);
            }).build());

    // 新末天然：矿石、树木、菌类、刷怪蛋等天然产物，图标用蓝宝石矿石
    public static final RegistryObject<CreativeModeTab> END_REVERIE_NATURE_TAB = CREATIVE_MODE_TABS.register("end_reverie_nature_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.end_reverie.nature_tab"))
            .icon(() -> iconOf(SAPPHIRE_ORE_ITEM))
            .displayItems((parameters, output) -> {
                // 矿石
                acceptItem(output, SILVER_ORE_ITEM);
                acceptItem(output, DEEPSLATE_SILVER_ORE_ITEM);
                acceptItem(output, SAPPHIRE_ORE_ITEM);
                acceptItem(output, BLACK_TOURMALINE_ORE_ITEM);
                acceptItem(output, MOONSTONE_ORE_ITEM);
                acceptItem(output, WHITE_STONE_ORE_ITEM);
                acceptItem(output, NETHER_IRON_ORE_ITEM);
                // 树木与土壤
                acceptItem(output, DENSE_TIMBER_ITEM);
                acceptItem(output, RICH_SOIL_ITEM);
                acceptItem(output, CAIN_SOIL_ITEM);
                acceptItem(output, CAIN_LOG_ITEM);
                acceptItem(output, CAIN_PLANKS_ITEM);
                acceptItem(output, CAIN_LEAVES_ITEM);
                acceptItem(output, CAIN_SAPLING_ITEM);
                // 菌类与幕
                acceptItem(output, CRIMSON_FUNGUS_STONE_ITEM);
                acceptItem(output, THICK_CRIMSON_FUNGUS_STONE_ITEM);
                acceptItem(output, CRIMSON_FUNGUS_ITEM);
                acceptItem(output, SLEEPING_FUNGUS_ITEM);
                acceptItem(output, ROLLING_MO);
                // 黑木系列
                acceptItem(output, BLACKWOOD_LOG_ITEM);
                acceptItem(output, BLACKWOOD_LEAVES_ITEM);
                acceptItem(output, BLACKWOOD_BURL_ITEM);
                acceptItem(output, BLACKWOOD_PLANKS_ITEM);
                acceptItem(output, BLACKWOOD_TRAPDOOR_ITEM);
                acceptItem(output, BLACKWOOD_INGOT);
                acceptItem(output, BLACKWOOD_PILL);
                // 冰雪城堡与冰原方块
                acceptItem(output, CASTLE_ICE_ITEM);
                acceptItem(output, HEART_ICE_ITEM);
                acceptItem(output, ICE_CHANDELIER_ITEM);
                acceptItem(output, ICE_WALL_LAMP_ITEM);
                // 刷怪蛋
                acceptItem(output, ICE_QUEEN_SPAWN_EGG);
                acceptItem(output, DESPAIR_ICE_SCULPTURE_SPAWN_EGG);
                acceptItem(output, LOWER_VAMPIRE_SPAWN_EGG);
                acceptItem(output, ADVANCED_VAMPIRE_SPAWN_EGG);
                acceptItem(output, GARGOYLE_SPAWN_EGG);
                acceptItem(output, WEREWOLF_SPAWN_EGG);
                acceptItem(output, TULOMERO_SPAWN_EGG);
                acceptItem(output, FRENZIED_ENDERMAN_SPAWN_EGG);
                acceptItem(output, END_PORTAL_GUARDIAN_SPAWN_EGG);
                acceptItem(output, OGNA_SPAWN_EGG);
                acceptItem(output, ENDER_SPRITE_SPAWN_EGG);
            }).build());

    // 连到未安装本模组新版（或物品较少的旧版）的服务器时，Forge 会用服务端注册表快照覆盖客户端注册表，
    // 本模组新增的注册对象会变为 not present，此时直接 .get() 会抛 NPE。
    // 创造栏构建/图标绘制都发生在客户端每帧可触发的路径上，统一先判存在再取，避免打开创造物品栏崩溃。
    private static void acceptItem(CreativeModeTab.Output output, RegistryObject<? extends net.minecraft.world.level.ItemLike> item) {
        if (item != null && item.isPresent()) {
            output.accept(item.get());
        }
    }

    private static void acceptPotion(CreativeModeTab.Output output, RegistryObject<net.minecraft.world.item.alchemy.Potion> potion) {
        if (potion == null || !potion.isPresent()) return;
        potion.getHolder().ifPresent(holder -> output.accept(
                net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION, holder)));
    }

    private static net.minecraft.world.item.ItemStack iconOf(RegistryObject<? extends Item> item) {
        if (item != null && item.isPresent()) {
            return item.get().getDefaultInstance();
        }
        return new net.minecraft.world.item.ItemStack(Items.STONE);
    }

    public EndReverie(FMLJavaModLoadingContext context) {
        var modBusGroup = context.getModBusGroup();

        // 该隐族城堡 / 狼人巢穴：自定义结构类型与模板 Piece 类型（必须在注册表冻结前通过 RegisterEvent 注册）
        net.minecraftforge.registries.RegisterEvent.getBus(modBusGroup).addListener(event -> {
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE,
                id("cain_castle"), () -> CainCastleStructure.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_PIECE,
                id("cain_castle_piece"), () -> CainCastlePiece.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE,
                id("werewolf_den"), () -> WerewolfDenStructure.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_PIECE,
                id("werewolf_den_piece"), () -> WerewolfDenPiece.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE,
                id("ice_castle"), () -> IceCastleStructure.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_PIECE,
                id("ice_castle_piece"), () -> IceCastlePiece.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE,
                id("snowland_victory_shrine"), () -> SnowlandVictoryShrineStructure.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_PIECE,
                id("snowland_victory_shrine_piece"), () -> SnowlandVictoryShrinePiece.TYPE);
            // 末地庄园（/locate structure end_reverie:end_manor）
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE,
                id("end_manor"), () -> EndManorStructure.TYPE);
            // 末地庄园灯塔检索条目（/locate structure end_reverie:end_manor_lighthouse），与庄园共用候选网格
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_TYPE,
                id("end_manor_lighthouse"), () -> EndManorLighthouseStructure.TYPE);
            event.register(net.minecraft.core.registries.Registries.STRUCTURE_PLACEMENT,
                id("end_manor_lighthouse"),
                () -> (net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType<?>)
                    EndManorLighthousePlacement.TYPE);
        });

        // 空手右键巨浪的客户端→服务端网络通道
        OceanWaveNetwork.register();
        // 玻璃瓶捕捉末影精灵的客户端→服务端网络通道（多人延迟下服务端位置判定兜底）
        EnderSpriteCatchNetwork.register();
        // 冰雪女皇交易界面的兑换请求通道
        IceQueenTradeNetwork.register();
        // 冰原皇冠召唤暴风雪（潜行 + 空手右键空气）的客户端→服务端网络通道
        IceCrownNetwork.register();
        // 裁世之刃右键地刺 → 左键大范围一刀斩碎的客户端→服务端请求通道
        FinalBladeNetwork.register();
        // 格式化裁世之刃：左键裂痕区域 → 天裂灌浆的客户端→服务端请求通道
        FormattedCleaveNetwork.register();

        // Register the commonSetup method for modloading
        FMLCommonSetupEvent.getBus(modBusGroup).addListener(this::commonSetup);

        // Register the Deferred Register to the mod event bus so blocks get registered
        BLOCKS.register(modBusGroup);
        // 亡灵属性抗性必须先于物品注册，供百灵合金套属性修饰器引用
        UndeadResistance.ATTRIBUTES.register(modBusGroup);
        // Register the Deferred Register to the mod event bus so items get registered
        ITEMS.register(modBusGroup);
        // Register the Deferred Register to the mod event bus so tabs get registered
        CREATIVE_MODE_TABS.register(modBusGroup);
        // Register block entities
        BLOCK_ENTITY_TYPES.register(modBusGroup);
        // Register menus
        MENU_TYPES.register(modBusGroup);
        // 生物实体与状态效果
        ENTITY_TYPES.register(modBusGroup);
        VampireEffects.MOB_EFFECTS.register(modBusGroup);
        EFFECTS.register(modBusGroup);
        POTIONS.register(modBusGroup);
        net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent.BUS.addListener(MightyBrewing::register);
        net.minecraftforge.event.entity.living.MobEffectEvent.Added.BUS.addListener(MightyGripPermanent::onEffectAdded);
        net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish.BUS.addListener(MightyGripPermanent::onPotionFinish);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener(MightyGripPermanent::onPlayerLoggedIn);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.BUS.addListener(MightyGripPermanent::onPlayerRespawn);
        EntityJoinLevelEvent.BUS.addListener(MightyGripPermanent::onEntityJoinLevel);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(MightyGripPermanent::onPlayerTick);
        // 海洋药水：酿造、永久水肺与海洋生物和平、空手右键巨浪
        net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent.BUS.addListener(OceanBrewing::register);
        // 药引按瓶消耗：一瓶药引只酿一瓶药水（3 粗制 + 1 药引 → 1 药水 + 2 粗制）
        net.minecraftforge.event.brewing.PotionBrewEvent.Post.BUS.addListener(PotionBrewFixEvents::onBrewed);
        net.minecraftforge.event.entity.living.MobEffectEvent.Added.BUS.addListener(OceanAttunementPermanent::onEffectAdded);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener(OceanAttunementPermanent::onPlayerLoggedIn);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.BUS.addListener(OceanAttunementPermanent::onPlayerRespawn);
        EntityJoinLevelEvent.BUS.addListener(OceanAttunementPermanent::onEntityJoinLevel);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(OceanAttunementPermanent::onPlayerTick);
        net.minecraftforge.event.entity.living.LivingHurtEvent.BUS.addListener(OceanPactEvents::onLivingHurt);
        net.minecraftforge.event.entity.living.LivingChangeTargetEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingChangeTargetEvent>) OceanPactEvents::onChangeTarget);
        net.minecraftforge.event.entity.living.LivingAttackEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingAttackEvent>) OceanPactEvents::onLivingAttack);
        PlayerInteractEvent.RightClickEmpty.BUS.addListener(OceanPactEvents::onRightClickEmpty);
        PlayerInteractEvent.RightClickItem.BUS.addListener(OceanPactEvents::onRightClickItem);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(
            OceanPactEvents::onPlayerLoggedOut);
        // 末影精灵：手持玻璃瓶右键时通知服务端尝试捕捉（扩大范围 + 延迟兜底）
        PlayerInteractEvent.EntityInteract.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.EntityInteract>) EnderSpriteCatchEvents::onEntityInteract);
        PlayerInteractEvent.RightClickItem.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.RightClickItem>) EnderSpriteCatchEvents::onRightClickItem);
        // 方块/实体右键的巨浪判定已移到服务端交互结束后的 Mixin（BlockUseWaveMixin / EntityInteractWaveMixin），
        // 避免打开箱子等有效交互也被当成空手右键触发。
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(OceanPactEvents::onPlayerTick);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(OceanWave::onLevelTick);
        // 根源药水：60 秒旁观者模式与恢复
        net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent.BUS.addListener(RootBrewing::register);
        net.minecraftforge.event.entity.living.MobEffectEvent.Added.BUS.addListener(RootSpectateEvents::onEffectAdded);
        net.minecraftforge.event.entity.living.MobEffectEvent.Expired.BUS.addListener(RootSpectateEvents::onEffectExpired);
        net.minecraftforge.event.entity.living.MobEffectEvent.Remove.BUS.addListener(RootSpectateEvents::onEffectRemove);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener(RootSpectateEvents::onPlayerLoggedIn);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(RootSpectateEvents::onPlayerTick);
        // 数据组件（银特质）
        DATA_COMPONENTS.register(modBusGroup);
        PLACEMENT_MODIFIER_TYPES.register(modBusGroup);
        FLUIDS.register(modBusGroup);
        FLUID_TYPES.register(modBusGroup);
        FEATURES.register(modBusGroup);
        SOUND_EVENTS.register(modBusGroup);
        STRUCTURE_PIECE_TYPES.register(modBusGroup);
        // 都蓝眼眸：玩家 capability（永久属性增益次数）
        net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent.getBus(modBusGroup)
            .addListener(AzureEyesCapability::register);
        net.minecraftforge.event.AttachCapabilitiesEvent.Entities.BUS.addListener(AzureEyesCapability::onAttach);
        net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS.addListener(AzureEyesCapability::onClone);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener(AzureEyesCapability::onLogin);
        // 苍蓝生命药水：粗制药水 + 都蓝眼眸的酿造台配方
        net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent.BUS.addListener(AzureLifePotionRecipe::register);
        // 晶影泪炼制浓稠药水：浓稠药水 + 晶影泪 -> 火药，完成后固定爆炸（每瓶浓稠药水 0.4 倍末影水晶爆炸）
        net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent.BUS.addListener(ThickPotionBrewing::register);

        // 下级吸血鬼：属性、生成规则、伤害事件
        EntityAttributeCreationEvent.BUS.addListener(EndReverie::onEntityAttributes);
        SpawnPlacementRegisterEvent.BUS.addListener(EndReverie::onSpawnPlacement);
        LivingDamageEvent.BUS.addListener(VampireEvents::onLivingDamage);
        net.minecraftforge.event.entity.player.CriticalHitEvent.BUS.addListener(
            io.github.dasylound.end_reverie.item.TemperedCrystalItem::onCriticalHit);
        LivingHurtEvent.BUS.addListener(VampireEvents::onLivingHurt);
        LivingHurtEvent.BUS.addListener(VampireTradeEvents::onLivingHurt);
        LivingHurtEvent.BUS.addListener(VampireTradeEvents::onPlayerHurt);
        LivingDeathEvent.BUS.addListener(VampireTradeEvents::onPlayerDeath);
        // 墨均：连击增伤提速、命中墨缚、切换武器/死亡/超时清零
        LivingHurtEvent.BUS.addListener(MojunItem::onLivingHurt);
        LivingEquipmentChangeEvent.BUS.addListener(MojunItem::onEquipmentChange);
        LivingDeathEvent.BUS.addListener(MojunItem::onDeath);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(MojunItem::onPlayerTick);
        // 墨均：长按攻击状态同步 + 服务端 15 格朝向锥伤害与减速
        MojunNetwork.register();
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(MojunCombat::onPlayerTick);
        LivingHurtEvent.BUS.addListener(MojunCombat::onHurt);
        LivingDeathEvent.BUS.addListener(MojunCombat::onDeath);
        // 恸哭吧，霜天中的小世界。：左键锁定通知 + 蓄力计时 + 冰锥伤害/世界冻结分帧结算
        WeepingFrostNetwork.register();
        // 雪国胜利之剑：左键切换剑灵实体（光炮与横扫走物品 use），自动格挡与近战取消
        SnowlandVictoryNetwork.register();
        net.minecraftforge.event.entity.living.LivingAttackEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingAttackEvent>)
                SnowlandVictoryCombat::onLivingAttack);
        net.minecraftforge.event.entity.player.AttackEntityEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.player.AttackEntityEvent>)
                SnowlandVictoryCombat::onAttackEntity);
        PlaceableBottleVisualSync.register();
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(WeepingFrostCombat::onPlayerTick);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(WeepingFrostCombat::onLevelTick);
        // 墨均：右键御剑飞行（惯性、每 10 格耗 1 耐久、退出免摔落、撞击套钻石长矛速度伤害）
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(MojunFlight::onPlayerTick);
        net.minecraftforge.event.entity.living.LivingFallEvent.BUS.addListener(MojunFlight::onLivingFall);
        LivingDeathEvent.BUS.addListener(MojunFlight::onDeath);
        // 血封眼眸：嗜血攻击回血 + 溢出补饱食度/饱和度
        LivingHurtEvent.BUS.addListener(BloodLustEvents::onLivingHurt);
        // 亡灵属性抗性：原版亡灵 + 吸血鬼/石像鬼伤害按抗性点数减免
        LivingHurtEvent.BUS.addListener(UndeadResistance::onLivingHurt);
        // 沉重套装：移速 -25%、伤害减半、反磨对手武器耐久、整套 10 点黄血每 2 秒回 1 点
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(HeavyArmorEvents::onPlayerTick);
        LivingHurtEvent.BUS.addListener(HeavyArmorEvents::onLivingHurt);
        // 代行者之剑：按主手叠放数量维护攻速临时修饰器（0.6/0.7/0.8），物品组件保持恒定以便拾回后合并堆叠
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(
            io.github.dasylound.end_reverie.item.ExecutorSwordItem::onPlayerTick);
        // 龙息合金装：任意部位抗火、每件 2.5% 固定免伤，整套 4 点黄血每 2 秒回 1 点
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(
            DragonBreathArmorEvents::onPlayerTick);
        LivingHurtEvent.BUS.addListener(
            (java.util.function.Predicate<LivingHurtEvent>) DragonBreathArmorEvents::onLivingHurt);
        // 龙鳞合金装：每件 5% 固定免伤、抗火、整套 6 点黄血每 2 秒回 1，
        // 靴子摔落保护 IV、护腿迅捷 I、胸甲荆棘 II、头盔夜视
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(
            DragonScaleArmorEvents::onPlayerTick);
        LivingHurtEvent.BUS.addListener(
            (java.util.function.Predicate<LivingHurtEvent>) DragonScaleArmorEvents::onLivingHurt);
        LivingHurtEvent.BUS.addListener(DragonScaleArmorEvents::onThornsAttack);
        // 渊海重弓：拉弓定身、重型箭水流、减速/流血/锁定必中、3×3 破坏
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(AbyssalBowEvents::onPlayerTick);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(AbyssalBowEvents::onLevelTick);
        net.minecraftforge.event.entity.ProjectileImpactEvent.BUS.addListener(AbyssalBowEvents::onProjectileImpact);
        LivingHurtEvent.BUS.addListener(AbyssalBowEvents::onLivingHurt);
        // 弹反长钺：右键格挡完全反弹伤害并跃起四格、高空左键触发风爆
        LivingHurtEvent.BUS.addListener(ParryHalberdEvents::onLivingHurt);
        LivingFallEvent.BUS.addListener(ParryHalberdEvents::onLivingFall);
        // 末影手里剑：重力效果逐 tick 向下拽
        net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent.BUS.addListener(
            EndShurikenEvents::onLivingTick);
        // 蟾宫望月夺云：左键快射单箭、右键蓄力钩爪、昼夜切换、自带无限
        MoonBowNetwork.register();
        net.minecraftforge.event.entity.player.AttackEntityEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.player.AttackEntityEvent>) MoonBowEvents::onAttackEntity);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(MoonBowEvents::onPlayerTick);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(MoonBowEvents::onLevelTick);
        net.minecraftforge.event.entity.ProjectileImpactEvent.BUS.addListener(MoonBowEvents::onProjectileImpact);
        LivingDeathEvent.BUS.addListener(MoonBowEvents::onDeath);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(MoonBowEvents::onLogout);
        // 葬枯枝爪：左键 7 伤 + 20% 枯树、右键枯手骨禁锢与枯木龙吟连携
        WitheredShakeNetwork.register();
        // 终焉末地权杖：右键按住/松开、左键空挥等按键边沿交由服务端裁决
        EndermanStaffNetwork.register();
        LivingHurtEvent.BUS.addListener(WitheredClawEvents::onLivingHurt);
        // 龙息剑 / 龙息鳞刃·孪生恐惧：双击、龙息阴燃、格挡互斥、直线龙息弹与原版末影龙龙息云
        LivingHurtEvent.BUS.addListener(
            (java.util.function.Predicate<LivingHurtEvent>) TwinTerrorEvents::onLivingHurt);
        LivingHurtEvent.BUS.addListener(TwinTerrorEvents::onZoneMitigationHurt);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(
            TwinTerrorEvents::onLevelTick);
        net.minecraftforge.event.entity.living.MobEffectEvent.Remove.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.MobEffectEvent.Remove>)
                TwinTerrorEvents::onEffectRemove);
        // 龙炎·终末赭霆裁世：左键天罚、下蹲格挡、右键三向岩浆地刺、拒死回归与主场优势
        LivingHurtEvent.BUS.addListener(
            (java.util.function.Predicate<LivingHurtEvent>) FinalBladeEvents::onLivingHurt);
        net.minecraftforge.event.entity.living.LivingAttackEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingAttackEvent>)
                FinalBladeEvents::onLivingAttack);
        LivingDeathEvent.BUS.addListener(
            (java.util.function.Predicate<LivingDeathEvent>) FinalBladeEvents::onLivingDeath);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(FinalBladeEvents::onPlayerTick);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(FinalBladeEvents::onLevelTick);
        net.minecraftforge.event.entity.living.MobEffectEvent.Remove.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.MobEffectEvent.Remove>)
                FinalBladeEvents::onEffectRemove);
        net.minecraftforge.event.entity.living.MobEffectEvent.Expired.BUS.addListener(
            FinalBladeEvents::onEffectExpired);
        // 格式化裁世之刃：1000 虚空伤害 + 雷暴/龙息、峡谷裂痕与天裂灌浆、格式化死亡回归
        LivingHurtEvent.BUS.addListener(
            (java.util.function.Predicate<LivingHurtEvent>) FormattedCleaveEvents::onLivingHurt);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(FormattedCleaveEvents::onLevelTick);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(WitheredClawEvents::onPlayerTick);
        net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent.BUS.addListener(WitheredClawEvents::onLivingTick);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(WitheredClawEvents::onLogout);
        // 银粉临时附魔：副手银粉 + 主手原版工具/盔甲右键
        PlayerInteractEvent.RightClickItem.BUS.addListener(SilverPowderEnchantEvent::onRightClickItem);
        // 银十字架与高级吸血鬼交易 / 友方输血与治疗
        PlayerInteractEvent.EntityInteract.BUS.addListener(VampireTradeEvents::onEntityInteract);
        // 聊天栏 /stop @ <高级吸血鬼名> <玩家名>：标记友方单位
        CommandEvent.BUS.addListener((java.util.function.Predicate<CommandEvent>) VampireStopCommand::onCommand);
        // 末影守门人 / 狂暴末影人：传送门锁定、Boss 掉落开门、护甲穿透、末地对半生成
        PlayerInteractEvent.RightClickBlock.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.RightClickBlock>) GuardianEvents::onRightClickBlock);
        LivingDeathEvent.BUS.addListener(GuardianEvents::onBossDeath);
        LivingDamageEvent.BUS.addListener(GuardianEvents::onLivingDamage);
        EntityJoinLevelEvent.BUS.addListener(
            (java.util.function.Predicate<EntityJoinLevelEvent>) GuardianEvents::onEntityJoin);
        // 末影龙出场时在龙周围补足 2 只末影守卫
        EntityJoinLevelEvent.BUS.addListener(EnderGuardianSpawnEvents::onEntityJoin);
        // 末影龙分阶段战斗：脆化额外伤害（每级 +2，抗性提升可减免）、龙牙尖刺队列推进
        LivingDamageEvent.BUS.addListener(DragonPhaseCombat::onLivingDamage);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(
            DragonPhaseCombat::onLevelTick);
        // 绯菌岩 / 绯菌 / 睡菌 / 幕：死亡蔓延、末影类远离与吸引、剑适宜采集、龙息瓶舀幕
        LivingDeathEvent.BUS.addListener(FungusEvents::onLivingDeath);
        BlockEvent.BreakEvent.BUS.addListener(FungusEvents::onFungusBroken);
        EntityJoinLevelEvent.BUS.addListener(FungusEvents::onEntityJoin);
        net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed.BUS.addListener(FungusEvents::onBreakSpeed);
        PlayerInteractEvent.RightClickBlock.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.RightClickBlock>) RollingMoItem::onRightClickBlock);
        // 黑木在砂轮加工成黑木锭
        PlayerInteractEvent.RightClickBlock.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.RightClickBlock>) BlackwoodEvents::onGrindstone);
        PlayerInteractEvent.RightClickBlock.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.RightClickBlock>) event -> {
                if (event.getLevel().isClientSide() || event.getEntity().isCrouching()) return false;
                return EndStoneGateBlock.rotateGate(event.getLevel(), event.getPos(),
                    event.getLevel().getBlockState(event.getPos()), event.getEntity());
            });
        // 饰品系统：物品存于玩家 BODY 装备位，服务端每 tick 比对并广播同步；客户端只发动作请求
        AccessoryNetwork.register();
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(Accessories::onPlayerTick);
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(Accessories::onLogin);
        // 银质电池：登入时告知客户端服务端支持充电意图消息
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(SilverBatteryCharging::onLogin);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(Accessories::onLogout);
        PlayerEvent.Clone.BUS.addListener(Accessories::onClone);
        // 灾厄之子护符：空手佩戴时取消原版左键近战，由网络动作包结算横向/纵向斩击。
        // 右键不与箱子/终端/村民等原版交互抢按键：交互成功时不发斩击（见 AmuletInteractionGuard 与 ServerPlayerGameModeUseItemOnMixin）。
        net.minecraftforge.event.entity.player.AttackEntityEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.player.AttackEntityEvent>)
                CalamityAmuletCombat::onAttackEntity);
        PlayerInteractEvent.LeftClickBlock.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.LeftClickBlock>)
                CalamityAmuletCombat::onLeftClickBlock);
        // 客户端：模型层与渲染器
        EntityRenderersEvent.RegisterLayerDefinitions.BUS.addListener(EndReverie::onRegisterLayers);
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(EndReverie::onRegisterRenderers);
        EntityRenderersEvent.AddLayers.BUS.addListener(EndReverie::onAddLayers);

        // 炼狱厨子专用配方类型与序列化器
        INFERNAL_CHEF_RECIPE_TYPES.register(modBusGroup);
        INFERNAL_CHEF_RECIPE_SERIALIZERS.register(modBusGroup);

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

        // 罚斫斧：击杀猪灵/凋零骷髅时 10% 掉头颅
        LivingDropsEvent.BUS.addListener(ModEvents::onPunishingAxeHeadDrop);

        // 吸血鬼掉落：吸血鬼之心（下级/高级通用）、该隐族石板（高级 20%）、血封眼眸（高级 5%）
        LivingDropsEvent.BUS.addListener(VampireDropEvents::onVampireDrops);

        // 狼人 / 石像鬼掉落：各项独立判定，可同时掉落多种
        LivingDropsEvent.BUS.addListener(WerewolfGargoyleDropEvents::onMonsterDrops);
        // 海怪图洛美罗掉落：怪力腕足
        LivingDropsEvent.BUS.addListener(TulomeroDropEvents::onTulomeroDrops);
        // 海龙欧格娜掉落：海龙鳞片 3~4、欧格娜之角 50% 1 个
        LivingDropsEvent.BUS.addListener(OgnaDropEvents::onOgnaDrops);
        // 绝望冰雕掉落：霜降石角 50% 1 个
        LivingDropsEvent.BUS.addListener(DespairIceSculptureDropEvents::onDrops);
        // 多姆卡利虫：击杀野外个体必掉多姆卡利之杖
        LivingDropsEvent.BUS.addListener(DomkaliWormDropEvents::onDrops);

        // 终焉末地权杖：携带免疫、仇恨转移、双弹药技能与牵引
        net.minecraftforge.event.entity.living.LivingChangeTargetEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingChangeTargetEvent>)
                EndermanStaffEvents::onChangeTarget);
        net.minecraftforge.event.entity.living.LivingAttackEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingAttackEvent>)
                EndermanStaffEvents::onLivingAttack);
        net.minecraftforge.event.entity.player.AttackEntityEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.player.AttackEntityEvent>)
                EndermanStaffEvents::onAttackEntity);
        PlayerInteractEvent.LeftClickBlock.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.LeftClickBlock>)
                EndermanStaffEvents::onLeftClickBlock);
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(
            EndermanStaffEvents::onLevelTick);

        // 狂暴末影人：2% 极低概率直接掉影化粉（主链路仍是研钵 + 工作台）
        LivingDropsEvent.BUS.addListener(FrenziedEndermanDropEvents::onFrenziedEndermanDrops);

        // 宝石：沙漠神殿 / 沙漠村庄箱子 20% 掉托帕石（往原版战利品表追加一个池）
        LootTableLoadEvent.BUS.addListener(ModEvents::onLootTableLoad);

        // 黑碧玺矿石：弱避雷针（雷击落点附近有小半径矿石时重定向过来）
        EntityJoinLevelEvent.BUS.addListener(ModEvents::onEntityJoinLightning);
        net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed.BUS.addListener(ModEvents::onGemOreBreakSpeed);
        net.minecraftforge.event.entity.player.PlayerEvent.ItemSmeltedEvent.BUS.addListener(ModEvents::onGemSmelted);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(ModEvents::onCrystalEquipTick);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(VioletSurgeItem::onPullTick);
        BlockEvent.BreakEvent.BUS.addListener(ModEvents::onIronWillStoneBreak);
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(LowerVampirePopulation::onServerTick);
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(CainCastleEntities::ensureCastleVampires);
        net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn.BUS.addListener(LowerVampirePopulation::onFinalizeSpawn);
        net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn.BUS.addListener(WerewolfPopulation::onFinalizeSpawn);
        net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn.BUS.addListener(TulomeroPopulation::onFinalizeSpawn);
        net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn.BUS.addListener(OgnaPopulation::onFinalizeSpawn);
        // 绝望冰雕：自然生成逐只把关，每片冰原（96 格内）最多 2 只
        net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn.BUS.addListener(DespairIceSculptureEntity::onFinalizeSpawn);
        // 雪国胜利之剑神龛：记录玩家击杀绝望冰雕的位置（拔剑条件之一）
        LivingDeathEvent.BUS.addListener(SnowlandVictoryShrine::onLivingDeath);
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(OgnaPopulation::onServerTick);
        // 图洛美罗：每 60 tick 在玩家周围远海寻找候选点主动生成（700 格内不生成第二只）
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(TulomeroPopulation::onServerTick);
        // 图洛美罗墨汁云：持续堆积墨鱼墨汁粒子并遮蔽视线
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(TulomeroInkClouds::onServerTick);
        // 冰雪城堡：宫殿防刷怪、女皇掉落冰原皇冠、暴风雪驱动、皇冠免疫所有冻伤与召唤暴风雪
        net.minecraftforge.event.entity.living.MobSpawnEvent.PositionCheck.BUS.addListener(IceCastleGuardEvents::onPositionCheck);
        LivingDropsEvent.BUS.addListener(IceCastleGuardEvents::onLivingDrops);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(IceCastleGuardEvents::onPlayerTick);
        net.minecraftforge.event.entity.living.LivingAttackEvent.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingAttackEvent>)
                IceCastleGuardEvents::onLivingAttack);
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(IceCastleGuardEvents::onServerTick);
        PlayerInteractEvent.RightClickEmpty.BUS.addListener(IceCastleGuardEvents::onRightClickEmpty);
        PlayerInteractEvent.RightClickBlock.BUS.addListener(
            (java.util.function.Predicate<PlayerInteractEvent.RightClickBlock>) IceCastleGuardEvents::onRightClickBlock);

        // 石晶：末影水晶爆炸炸掉花岗岩/闪长岩/安山岩/凝灰岩/玄武岩时小概率掉落
        net.minecraftforge.event.level.ExplosionEvent.Detonate.BUS.addListener(ModEvents::onEndCrystalExplosion);

        // Register our mod's ForgeConfigSpec so that Forge can create and load the config file for us
        context.registerConfig(ModConfig.Type.COMMON, Config.SPEC);

        // 三种新末药水专属贴图：必须在 AddPackFindersEvent 触发前（mod 构造期）注册虚拟覆盖包
        if (net.minecraftforge.fml.loading.FMLLoader.getDist() == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            PotionModelPack.init();
            // 巨浪 / 护符纵斩自定义快捷键（原版「控制 → 按键绑定」界面）
            net.minecraftforge.client.event.RegisterKeyMappingsEvent.BUS.addListener(
                EndReverieKeyBinds::register);
            // 代行者之剑：快捷栏上方的三段式蓄力条（参考马匹跳跃条）。
            // 必须在 mod 构造期登记：ForgeLayeredDraw.init 在 Gui 构造时就会触发 AddGuiOverlayLayersEvent 解析图层顺序，
            // 这早于 FMLClientSetupEvent，登记晚了会收不到事件（蓄力条不显示）。
            net.minecraftforge.client.event.AddGuiOverlayLayersEvent.BUS.addListener(
                ExecutorSwordClient::onAddGuiLayers);
        }
    }

    /** 注册吸血鬼系、召唤物、石像鬼与狼人属性 */
    private static void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(LOWER_VAMPIRE.get(), LowerVampireEntity.createAttributes().build());
        event.put(ADVANCED_VAMPIRE.get(), AdvancedVampireEntity.createAttributes().build());
        event.put(BLOODTHIRSTY_BAT.get(), BloodthirstyBatEntity.createAttributes().build());
        event.put(GARGOYLE.get(), GargoyleEntity.createAttributes().build());
        event.put(WEREWOLF.get(), WerewolfEntity.createAttributes().build());
        event.put(TULOMERO.get(), TulomeroEntity.createAttributes().build());
        event.put(FRENZIED_ENDERMAN.get(), FrenziedEnderManEntity.createAttributes().build());
        event.put(END_PORTAL_GUARDIAN.get(), EndPortalGuardianEntity.createAttributes().build());
        event.put(OGNA.get(), OgnaEntity.createAttributes().build());
        event.put(END_GUARDIAN.get(), EnderGuardianEntity.createAttributes().build());
        event.put(ENDER_SPRITE.get(), EnderSpriteEntity.createAttributes().build());
        event.put(DOMKALI_WORM.get(), DomkaliWormEntity.createAttributes().build());
        event.put(ICE_QUEEN.get(), IceQueenEntity.createAttributes().build());
        event.put(DESPAIR_ICE_SCULPTURE.get(), DespairIceSculptureEntity.createAttributes().build());
        event.put(ENDMAN_SERVANT.get(), EndermanServantEntity.createAttributes().build());
        event.put(FRENZIED_ENDMAN_SERVANT.get(), FrenziedEndermanServantEntity.createAttributes().build());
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
        // 图洛美罗：仅远海（海洋群系、深水 ≥12 格、离岸 ≥24 格），且与任意同类间隔 ≥700 格
        event.register(TULOMERO.get(), SpawnPlacementTypes.IN_WATER,
            net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,
            TulomeroEntity::checkTulomeroSpawnRules,
            SpawnPlacementRegisterEvent.Operation.REPLACE);
        // 海龙欧格娜：仅远海（深水 ≥16 格、离岸 ≥32 格），且与任意同类间隔 ≥2000 格
        event.register(OGNA.get(), SpawnPlacementTypes.IN_WATER,
            net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,
            OgnaEntity::checkOgnaSpawnRules,
            SpawnPlacementRegisterEvent.Operation.REPLACE);        // 末影精灵：只在末地维度自然生成（末地各群系），刷怪蛋 / 瓶装放出不受限
        event.register(ENDER_SPRITE.get(), SpawnPlacementTypes.ON_GROUND,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            EnderSpriteEntity::checkEnderSpriteSpawnRules,
            SpawnPlacementRegisterEvent.Operation.REPLACE);
        // 多姆卡利虫：暂未配置自然生成群系（仅刷怪蛋 / 法杖召唤），先登记常规地面生成规则备用
        event.register(DOMKALI_WORM.get(), SpawnPlacementTypes.ON_GROUND,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            net.minecraft.world.entity.monster.Monster::checkMonsterSpawnRules,
            SpawnPlacementRegisterEvent.Operation.REPLACE);
        // 绝望冰雕：冰原群系地表 1~2 只（附近 96 格已有 2 只则不再生成），白天也可生成
        event.register(DESPAIR_ICE_SCULPTURE.get(), SpawnPlacementTypes.ON_GROUND,
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            DespairIceSculptureEntity::checkSpawnRules,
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
        event.registerLayerDefinition(TulomeroModel.LAYER_LOCATION, TulomeroModel::createBodyLayer);
        event.registerLayerDefinition(EndPortalGuardianModel.LAYER_LOCATION, EndPortalGuardianModel::createBodyLayer);
        event.registerLayerDefinition(OgnaModel.LAYER_LOCATION, OgnaModel::createBodyLayer);
        event.registerLayerDefinition(EnderGuardianModel.LAYER_LOCATION, EnderGuardianModel::createBodyLayer);
        event.registerLayerDefinition(EnderSpriteModel.LAYER_LOCATION, EnderSpriteModel::createBodyLayer);
        event.registerLayerDefinition(DomkaliWormModel.LAYER_LOCATION, DomkaliWormModel::createBodyLayer);
        event.registerLayerDefinition(IceQueenModel.LAYER_LOCATION, IceQueenModel::createBodyLayer);
        event.registerLayerDefinition(DespairIceSculptureModel.LAYER_LOCATION, DespairIceSculptureModel::createBodyLayer);
        event.registerLayerDefinition(NecklaceAccessoryModel.LAYER_LOCATION, NecklaceAccessoryModel::createBodyLayer);
    }

    /** 玩家渲染器挂载饰品图层（宽/细两种手臂模型都挂） */
    private static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.world.entity.player.PlayerModelType type : event.getModelTypes()) {
            net.minecraft.client.renderer.entity.player.AvatarRenderer<net.minecraft.client.player.AbstractClientPlayer> renderer =
                event.getPlayerRenderer(type);
            if (renderer != null) {
                renderer.addLayer(new AccessoryRenderLayer(renderer, event.getEntityModels()));
            }
        }
    }

    /** 注册实体渲染器（客户端） */
    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LOWER_VAMPIRE.get(), LowerVampireRenderer::new);
        event.registerEntityRenderer(ADVANCED_VAMPIRE.get(), AdvancedVampireRenderer::new);
        event.registerBlockEntityRenderer(BOUNDARY_LIGHT_HILT_BE.get(), BoundaryLightHiltRenderer::new);
        event.registerBlockEntityRenderer(PLACED_BOTTLE_BE.get(), PlaceableBottleRenderer::new);
        event.registerBlockEntityRenderer(END_STONE_GATE_BE.get(), EndStoneGateRenderer::new);
        event.registerEntityRenderer(BLOODTHIRSTY_BAT.get(),
            net.minecraft.client.renderer.entity.BatRenderer::new);
        event.registerEntityRenderer(MAGIC_ORB_ENTITY.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        event.registerEntityRenderer(BLOOD_SPIKE.get(), BloodSpikeRenderer::new);
        event.registerEntityRenderer(GARGOYLE.get(), GargoyleRenderer::new);
        event.registerEntityRenderer(WEREWOLF.get(), WerewolfRenderer::new);
        event.registerEntityRenderer(TULOMERO.get(), TulomeroRenderer::new);
        event.registerEntityRenderer(TULOMERO_INK.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 2.2F, true));
        event.registerEntityRenderer(FRENZIED_ENDERMAN.get(), FrenziedEnderManRenderer::new);
        event.registerEntityRenderer(END_PORTAL_GUARDIAN.get(), EndPortalGuardianRenderer::new);
        event.registerEntityRenderer(OGNA.get(), OgnaRenderer::new);
        event.registerEntityRenderer(END_GUARDIAN.get(), EnderGuardianRenderer::new);
        event.registerEntityRenderer(ENDER_SPRITE.get(), EnderSpriteRenderer::new);
        event.registerEntityRenderer(DOMKALI_WORM.get(), DomkaliWormRenderer::new);
        event.registerEntityRenderer(ICE_QUEEN.get(), IceQueenRenderer::new);
        event.registerEntityRenderer(DESPAIR_ICE_SCULPTURE.get(), DespairIceSculptureRenderer::new);
        // 水炮体积在 4 倍雪球基础上再放大 3 倍 → 12 倍
        event.registerEntityRenderer(OGNA_WATER_CANNON.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 12.0F, true));
        event.registerEntityRenderer(END_SHURIKEN_PROJECTILE.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        event.registerEntityRenderer(SOUL_RETURN_PEARL_ENTITY.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        event.registerEntityRenderer(MOON_HOOK_PROJECTILE.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        event.registerEntityRenderer(WITHERED_EFFECT.get(), WitheredEffectRenderer::new);
        event.registerEntityRenderer(END_DRAGON_CRYSTAL_PROJECTILE.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.4F, true));
        event.registerEntityRenderer(FORMATTED_END_DRAGON_CRYSTAL_PROJECTILE.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.4F, true));
        // 狐猫优化版补丁：补齐终焉龙晶/格式化终焉龙晶根须实体渲染器，避免生成根须时崩溃
        event.registerEntityRenderer(END_DRAGON_CRYSTAL_ROOTS.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        event.registerEntityRenderer(FORMATTED_END_DRAGON_CRYSTAL_ROOTS.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.5F, true));
        event.registerEntityRenderer(ENDMAN_SERVANT.get(), EndermanServantRenderer::new);
        event.registerEntityRenderer(FRENZIED_ENDMAN_SERVANT.get(), EndermanServantRenderer::new);
        event.registerEntityRenderer(ENDERMAN_STAFF_PEARL.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.5F, true));
        event.registerEntityRenderer(SERVANT_ENDER_PEARL.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        event.registerEntityRenderer(ENDERMAN_STAFF_BEAM.get(), EndermanStaffBeamRenderer::new);
        event.registerEntityRenderer(DRAGON_BREATH_BOLT.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.4F, true));
        // 石化石像方块 RenderShape.INVISIBLE，外观由常驻的 GargoyleEntity 渲染器绘制（灰石贴图）
        // 冰弹：冰雪女皇周身发射的冰弹（外观为 ICE_BOLT 物品，缩小版抛射物）
        event.registerEntityRenderer(ICE_BOLT_ENTITY.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.0F, true));
        // 恸哭雪块：左键技能从敌人头顶落下的雪方块（外观为雪块物品模型）
        event.registerEntityRenderer(SNOW_CRUSH.get(),
            ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(ctx, 1.1F, true));
        // 雪国胜利之剑的剑灵实体
        event.registerEntityRenderer(SNOWLAND_VICTORY_SWORD_ENTITY.get(),
            SnowlandVictorySwordRenderer::new);
        // 雪国胜利之剑神龛（插在冰原最高方块上的剑）
        event.registerBlockEntityRenderer(SNOWLAND_VICTORY_SWORD_SHRINE_BE.get(),
            SnowlandVictoryShrineRenderer::new);
        // 代行者之剑：蓄力发射的飞剑
        event.registerEntityRenderer(EXECUTOR_SWORD_PROJECTILE.get(),
            ExecutorSwordProjectileRenderer::new);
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
            if (DENSE_TIMBER_ITEM.isPresent()) event.accept(DENSE_TIMBER_ITEM.get());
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

                // 炼狱厨子：自定义熔炉 GUI 贴图
                net.minecraft.client.gui.screens.MenuScreens.register(
                    INFERNAL_CHEF_MENU.get(), InfernalChefScreen::new);

                // 末狱亘古之炉：复用原版熔炉界面，燃料锁定龙息瓶
                net.minecraft.client.gui.screens.MenuScreens.register(
                    ANCIENT_NETHER_FURNACE_MENU.get(), AncientNetherFurnaceScreen::new);

                // 淬炼台 GUI
                net.minecraft.client.gui.screens.MenuScreens.register(
                    QUENCH_TABLE_MENU.get(), QuenchTableScreen::new);

                // 龙息银质信号源转换器 GUI
                net.minecraft.client.gui.screens.MenuScreens.register(
                    DRAGON_BREATH_SILVER_CONVERTER_MENU.get(), DragonBreathSilverConverterScreen::new);

                // 银发电机 GUI（电池槽位）
                net.minecraft.client.gui.screens.MenuScreens.register(
                    SILVER_GENERATOR_MENU.get(), SilverGeneratorScreen::new);

                // 冰雪女皇交易 GUI
                net.minecraft.client.gui.screens.MenuScreens.register(
                    ICE_QUEEN_TRADE_MENU.get(), IceQueenTradeScreen::new);

                // 银粉用 cutout 渲染层：透明区域被裁剪，呈现红石粉那样的中心点状粉末，
                // 而不是 solid 层下一整块实心的"地毯"。
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                    SILVER_POWDER_BLOCK.get(),
                    net.minecraft.client.renderer.chunk.ChunkSectionLayer.CUTOUT);

                // 该隐树苗是 cross 交叉面模型，原版只给原版树苗硬编码了 cutout；
                // 自定义 SaplingBlock 默认落在 solid 层，放置后透明区会变成不透明黑底方块。
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                    CAIN_SAPLING.get(),
                    net.minecraft.client.renderer.chunk.ChunkSectionLayer.CUTOUT);

                // 绯菌 / 睡菌为 cross 模型，幕为半透明流体
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                    CRIMSON_FUNGUS_BLOCK.get(),
                    net.minecraft.client.renderer.chunk.ChunkSectionLayer.CUTOUT);
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                    SLEEPING_FUNGUS_BLOCK.get(),
                    net.minecraft.client.renderer.chunk.ChunkSectionLayer.CUTOUT);
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                    MO_FLUID_BLOCK.get(),
                    net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT);

                // 含冰原之心的冰：沿用冰的半透明渲染层（内含心形贴图）
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                    HEART_ICE.get(),
                    net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT);
            });

            // 枯木龙吟砸地：相机震动
            net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles.BUS.addListener(
                WitheredShakeNetwork::applyCameraShake);
            // 手持银特质物品的蓝白光晕粒子
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                SilverGlintParticles::onClientPostTick);
            // 渊海重弓拉弓时水流朝箭矢方向汇聚
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                AbyssalBowEvents::onClientPostTick);
            // 弹反长钺格挡时身前风息环绕
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                ParryHalberdEvents::onClientPostTick);
            // 末影手里剑：手持/蓄力紫色粒子汇聚
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                EndShurikenEvents::onClientPostTick);
            // 蟾宫望月夺云：左键钩锁信号 + 手持玉白粒子
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                MoonBowEvents::onClientPostTick);
            // 终焉龙晶：手持紫黑龙息环绕粒子
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                EndDragonCrystalClientParticles::onClientTick);
            // 终焉末地权杖：按键边沿（长按常驻光束、左键空挥召回仆从）与长矛姿态润色
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                EndermanStaffNetwork::onClientPostTick);
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                EndermanStaffPose::onClientTick);
            net.minecraftforge.client.event.RenderHandEvent.BUS.addListener(
                EndermanStaffPose::onRenderHand);

            // 墨均第一人称「抚剑入墨」动画（主手拿到即播）
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                MojunClientAnimation::onClientTick);
            // 恸哭吧，霜天中的小世界。：主手持有时的左键短按检测（发网络包给服务端锁定敌人）
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                WeepingFrostClient::onClientTick);
            // 灾厄之子护符：空手佩戴时左/右键短按检测（发网络包给服务端结算横向/纵向斩击）
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                CalamityAmuletClient::onClientTick);
            // 灾厄之子护符：斩击命中生物的横扫/竖直气浪特效与「一分为二」死亡动画（客户端表现）
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                CalamitySlashFx::onClientTick);
            // 银质电池：充电/开界面意图在原版右键处理前显式声明（解决潜行状态同步时序差）
            net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.BUS.addListener(
                (java.util.function.Predicate<net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered>)
                    SilverBatteryClient::onInteractionKey);
            net.minecraftforge.client.event.RenderLivingEvent.Post.BUS.addListener(
                (java.util.function.Consumer<net.minecraftforge.client.event.RenderLivingEvent.Post>)
                    CalamitySlashFx::onRenderLivingPost);
            // 雪国胜利之剑：左键切换剑灵、剑灵粒子与离手后隐藏手持模型
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                SnowlandVictoryClient::onClientTick);
            net.minecraftforge.client.event.RenderHandEvent.BUS.addListener(
                (java.util.function.Predicate<net.minecraftforge.client.event.RenderHandEvent>)
                    SnowlandVictoryClient::onRenderHand);
            net.minecraftforge.client.event.RenderHandEvent.BUS.addListener(
                MojunClientAnimation::onRenderHand);
            net.minecraftforge.client.event.RenderArmEvent.BUS.addListener(
                MojunClientAnimation::onRenderArm);
            // 御剑飞行视觉：仅脚下白色粒子升腾，手持剑与原有特效不受影响
            net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(
                MojunFlightVisual::onClientTick);
            // 所有视角可见的浮空墨均与裁决穿刺特效
            net.minecraftforge.client.event.RenderLivingEvent.Post.BUS.addListener(
                MojunFloatingSwordRenderer::onRenderLiving);
            // 开场「抚剑入墨」走 RenderHandEvent / RenderArmEvent 的 3D 路径，
            // 剑水平横在身前、右手自剑尖抚到剑柄；不再使用 GUI 覆盖层。
        }
    }
}
