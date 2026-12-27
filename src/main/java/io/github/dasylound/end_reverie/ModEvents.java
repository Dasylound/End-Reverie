package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;

/**
 * 事件监听：在良田上收割成熟作物时，额外掉落一份（产量翻倍）。
 * 作物是左键破坏收割，所以用方块破坏事件 BreakEvent。
 */
public final class ModEvents {
    private ModEvents() {}

    @SubscribeEvent
    public static void onBreakCrop(BlockEvent.BreakEvent event) {
        LevelAccessor level = event.getLevel();
        if (level.isClientSide()) return; // 只在服务端处理

        BlockPos pos = event.getPos();
        BlockState cropState = event.getState();

        // 被破坏的必须是成熟作物
        if (!(cropState.getBlock() instanceof CropBlock cropBlock) || !cropBlock.isMaxAge(cropState)) return;

        // 作物下方必须是良田
        BlockState below = level.getBlockState(pos.below());
        if (!(below.getBlock() instanceof RichSoilBlock)) return;

        ServerLevel serverLevel = (ServerLevel) level;

        // 拿到这份作物正常会掉的东西，再额外掉一份
        for (ItemStack drop : Block.getDrops(cropState, serverLevel, pos, null, event.getPlayer(), event.getPlayer().getMainHandItem())) {
            Block.popResource(serverLevel, pos, drop.copy());
        }
    }

    /**
     * 木镐挖坏时，50% 概率在被挖方块处掉落「摧枯朽木」。
     * BreakEvent 在扣耐久之前触发：若当前耐久 + 1 达到上限，
     * 说明这一下挖下去镐就会坏，此时和方块一起掉落材料。
     */
    @SubscribeEvent
    public static void onWoodenPickaxeBreak(BlockEvent.BreakEvent event) {
        LevelAccessor accessor = event.getLevel();
        if (accessor.isClientSide()) return; // 只在服务端处理

        ItemStack held = event.getPlayer().getMainHandItem();
        // 主手必须是原版木镐
        if (held.isEmpty() || held.getItem() != Items.WOODEN_PICKAXE) return;

        // 这一下挖下去会挖坏（挖方块固定扣 1 点耐久）
        if (held.getDamageValue() + 1 < held.getMaxDamage()) return;

        // 50% 概率，掉在被挖方块位置，和方块掉落物一起出现
        if (event.getPlayer().getRandom().nextFloat() < 0.5F) {
            Block.popResource((ServerLevel) accessor, event.getPos(),
                    EndReverie.DECAYED_WOOD.get().getDefaultInstance());
        }
    }

    /**
     * 罚斫斧：主手拿着它击杀猪灵或凋零骷髅时，10% 概率额外掉落对应头颅。
     */
    @SubscribeEvent
    public static void onPunishingAxeHeadDrop(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        EntityType<?> type = victim.getType();
        if (type != EntityType.PIGLIN && type != EntityType.WITHER_SKELETON) return;

        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (!player.getMainHandItem().is(EndReverie.PUNISHING_AXE.get())) return;
        if (player.getRandom().nextFloat() >= 0.1F) return;

        ItemStack head = type == EntityType.PIGLIN
            ? new ItemStack(net.minecraft.world.item.Items.PIGLIN_HEAD)
            : new ItemStack(net.minecraft.world.item.Items.WITHER_SKELETON_SKULL);
        event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(), head));
    }

    /**
     * 挖各种砂岩：5% 概率额外掉托帕石。
     * 砂岩没有统一 tag，按方块 ID 是否含 sandstone 判断（覆盖普通/红色/平滑/錾制/切制等变体）。
     */
    @SubscribeEvent
    public static void onBreakSandstone(BlockEvent.BreakEvent event) {
        LevelAccessor accessor = event.getLevel();
        if (accessor.isClientSide()) return;

        Identifier blockId = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock());
        if (blockId == null || !blockId.getPath().contains("sandstone")) return;

        if (event.getPlayer().getRandom().nextFloat() < 0.05F) {
            Block.popResource((ServerLevel) accessor, event.getPos(),
                EndReverie.TOPAZ.get().getDefaultInstance());
        }
    }

    /**
     * 沙漠神殿箱子：20% 概率掉托帕石。
     * 往原版战利品表追加一个池：一次 roll、条目为托帕石、条件 randomChance(0.2)。
     */
    @SubscribeEvent
    public static void onLootTableLoad(LootTableLoadEvent event) {
        if (event.getTable() == null) return;
        if (event.getName().equals(Identifier.fromNamespaceAndPath("minecraft", "chests/desert_pyramid"))) {
            LootPool pool = LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                .add(LootItem.lootTableItem(EndReverie.TOPAZ.get()))
                .when(LootItemRandomChanceCondition.randomChance(0.2F))
                .name("end_reverie_topaz")
                .build();
            event.getTable().addPool(pool);
        } else if (event.getName().equals(Identifier.fromNamespaceAndPath("minecraft", "chests/end_city_treasure"))) {
            // 末地城宝箱：石榴石与未知合金各自随机出现、数量随机
            LootPool garnetPool = LootPool.lootPool()
                .setRolls(UniformGenerator.between(1.0F, 3.0F))
                .add(LootItem.lootTableItem(EndReverie.GARNET.get()))
                .when(LootItemRandomChanceCondition.randomChance(0.30F))
                .name("end_reverie_end_city_garnet")
                .build();
            LootPool alloyPool = LootPool.lootPool()
                .setRolls(UniformGenerator.between(1.0F, 2.0F))
                .add(LootItem.lootTableItem(EndReverie.UNKNOWN_ALLOY.get()))
                .when(LootItemRandomChanceCondition.randomChance(0.15F))
                .name("end_reverie_end_city_alloy")
                .build();
            event.getTable().addPool(garnetPool);
            event.getTable().addPool(alloyPool);
        }
    }

    /**
     * 黑碧玺矿石：弱避雷针。
     * 闪电生成时，若落点水平半径 12 格内有黑碧玺矿石地面，把闪电重定向到该矿石上方。
     * 半径远小于原版避雷针的 128 格，故称"弱"。
     */
    @SubscribeEvent
    public static void onEntityJoinLightning(EntityJoinLevelEvent event) {
        Level level = event.getLevel();
        if (level.isClientSide()) return;

        Entity entity = event.getEntity();
        if (!(entity instanceof LightningBolt)) return;

        BlockPos strike = entity.blockPosition();
        BlockPos target = null;
        int nearestSq = Integer.MAX_VALUE;
        // 只扫地面一层：从落点高度上下各找 4 格
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq > 144 || distSq >= nearestSq) continue;
                for (int dy = -4; dy <= 4; dy++) {
                    BlockPos p = strike.offset(dx, dy, dz);
                    if (level.getBlockState(p).is(EndReverie.BLACK_TOURMALINE_ORE.get())) {
                        target = p;
                        nearestSq = distSq;
                        break;
                    }
                }
            }
        }
        if (target != null) {
            // 重定向到矿石上方一格
            entity.setPos(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5);
        }
    }

    /**
     * 三种宝石矿石：只有金镐 / 铜镐 / 银镐能正常速度挖。
     * 其他镐子（含木/石/铁/钻石/下界合金）也能挖坏，但速度压到原来的 8%，非常慢。
     * 掉落数 -1 由战利品表实现：白名单镐掉 1 个 + 20% 额外 1 个；其他镐只保留那 20% 额外 1 个。
     */
    @SubscribeEvent
    public static void onGemOreBreakSpeed(PlayerEvent.BreakSpeed event) {
        Block block = event.getState().getBlock();
        if (block != EndReverie.SAPPHIRE_ORE.get()
            && block != EndReverie.BLACK_TOURMALINE_ORE.get()
            && block != EndReverie.MOONSTONE_ORE.get()) return;

        ItemStack held = event.getEntity().getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (held.is(Items.GOLDEN_PICKAXE)
            || held.is(Items.COPPER_PICKAXE)
            || held.is(EndReverie.SILVER_PICKAXE.get())) return;

        event.setNewSpeed(Math.max(0.01F, event.getNewSpeed() * 0.08F));
    }

    /**
     * 钢铁意志：挖不适宜用镐的方块（非 mineable/pickaxe）时挖掘速度翻倍，即耗时减半。
     */
    @SubscribeEvent
    public static void onIronWillBreakSpeed(PlayerEvent.BreakSpeed event) {
        ItemStack held = event.getEntity().getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (!held.is(EndReverie.IRON_WILL.get())) return;
        if (event.getState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)) return;
        event.setNewSpeed(event.getNewSpeed() * 2.0F);
    }

    /** 原版石类白名单（不含砂岩等非石质方块）。 */
    private static final java.util.Set<Block> VANILLA_STONE_LIKE = java.util.Set.of(
        Blocks.STONE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE,
        Blocks.ANDESITE, Blocks.GRANITE, Blocks.DIORITE,
        Blocks.POLISHED_ANDESITE, Blocks.POLISHED_GRANITE, Blocks.POLISHED_DIORITE,
        Blocks.SMOOTH_STONE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
        Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
        Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE,
        Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS,
        Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES,
        Blocks.CHISELED_DEEPSLATE,
        Blocks.TUFF, Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS
    );

    /** 防止连锁破坏时递归触发本监听器。 */
    private static final ThreadLocal<Boolean> IRON_WILL_CHAINING = ThreadLocal.withInitial(() -> false);

    /**
     * 钢铁意志：挖掉原版石类方块时，以被挖方块为中心，沿玩家朝向水平 3 格、竖直 3 格的
     * 竖直 3×3 面内，破坏所有与被挖方块相同的方块（例：在 (1,1,1) 朝 +x 挖 (2,2,1)，
     * 破坏 (1,1,1)~(3,3,1)）。额外方块正常掉落，不消耗耐久。
     */
    @SubscribeEvent
    public static void onIronWillStoneBreak(BlockEvent.BreakEvent event) {
        if (IRON_WILL_CHAINING.get()) return;
        LevelAccessor accessor = event.getLevel();
        if (accessor.isClientSide()) return;
        Player player = event.getPlayer();
        if (!player.getMainHandItem().is(EndReverie.IRON_WILL.get())) return;

        Block origin = event.getState().getBlock();
        if (!VANILLA_STONE_LIKE.contains(origin)) return;

        net.minecraft.world.phys.Vec3 forward = player.getForward();
        int fx = Math.abs(forward.x) >= Math.abs(forward.z) ? (forward.x >= 0 ? 1 : -1) : 0;
        int fz = fx == 0 ? (forward.z >= 0 ? 1 : -1) : 0;
        BlockPos base = event.getPos();

        IRON_WILL_CHAINING.set(true);
        try {
            for (int step = -1; step <= 1; step++) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos target = base.offset(fx * step, dy, fz * step);
                    if (target.equals(base)) continue;
                    if (accessor.getBlockState(target).getBlock() == origin) {
                        accessor.destroyBlock(target, true);
                    }
                }
            }
        } finally {
            IRON_WILL_CHAINING.set(false);
        }
    }

    /** 记录每个玩家上一 tick 主手是否拿着晶胞，用于捕捉"切出"瞬间。 */
    private static final java.util.Map<Player, Boolean> CRYSTAL_IN_HAND =
        new java.util.WeakHashMap<>();

    /**
     * 鞣弱水御晶胞"切出"粒子：从背包/物品栏/副手把晶胞切到主手的瞬间，
     * 在手前生成少量末影微粒（6 颗），服务端发包让所有客户端可见。
     */
    @SubscribeEvent
    public static void onCrystalEquipTick(net.minecraftforge.event.TickEvent.PlayerTickEvent.Post event) {
        if (event.side() != net.minecraftforge.fml.LogicalSide.SERVER) return;
        Player player = event.player();
        boolean now = player.getMainHandItem().is(EndReverie.FRAIL_CRYSTAL_GRASP.get());
        boolean before = Boolean.TRUE.equals(CRYSTAL_IN_HAND.put(player, now));
        if (now && !before && player.level() instanceof ServerLevel level) {
            net.minecraft.world.phys.Vec3 forward = player.getForward();
            double x = player.getX() + forward.x * 0.7;
            double y = player.getY() + 1.2;
            double z = player.getZ() + forward.z * 0.7;
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                x, y, z, 6, 0.16, 0.16, 0.16, 0.02);
        }
    }

    /**
     * 烧炼宝石矿石时，玩家从熔炉取出产物有 20% 概率额外获得 1 个同种宝石。
     * 和挖掘掉落的"小概率爆两个"保持一致；普通熔炉与炼狱厨子都会触发。
     */
    @SubscribeEvent
    public static void onGemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        ItemStack smelted = event.getSmelting();
        if (smelted.isEmpty()) return;
        if (!smelted.is(EndReverie.SAPPHIRE.get())
            && !smelted.is(EndReverie.BLACK_TOURMALINE.get())
            && !smelted.is(EndReverie.MOONSTONE.get())) return;

        Player player = event.getEntity();
        if (player.getRandom().nextFloat() < 0.2F) {
            ItemStack bonus = smelted.copy();
            bonus.setCount(1);
            // 背包放不下就掉在脚下，避免吞掉奖励
            if (!player.getInventory().add(bonus)) {
                player.drop(bonus, false);
            }
        }
    }

    /**
     * 石晶：末影水晶爆炸炸掉花岗岩/闪长岩/安山岩/凝灰岩/玄武岩时，每块 5% 概率掉 1 个石晶。
     * 只在爆炸源是末影水晶实体时触发，普通 TNT / 厨子走火不触发。
     */
    @SubscribeEvent
    public static void onEndCrystalExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getExplosion().getDirectSourceEntity() instanceof EndCrystal)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        for (BlockPos pos : event.getAffectedBlocks()) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.GRANITE) && !state.is(Blocks.DIORITE)
                && !state.is(Blocks.ANDESITE) && !state.is(Blocks.TUFF)
                && !state.is(Blocks.BASALT)) continue;
            if (level.random.nextFloat() < 0.05F) {
                ItemEntity drop = new ItemEntity(level,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    new ItemStack(EndReverie.STONE_CRYSTAL.get()));
                drop.setDefaultPickUpDelay();
                level.addFreshEntity(drop);
            }
        }
    }
}
