package io.github.dasylound.end_reverie;

import java.util.List;

import net.minecraft.world.entity.npc.villager.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraftforge.event.village.WandererTradesEvent;

/**
 * 流浪商人交易池扩展：
 * 杂货池（5 抽 73）新增：64 绿宝石块 -> 使徒之剑（1 次）、1 绿宝石 -> 浓稠药水（2 次）、
 * 2 绿宝石 -> 1 个新增宝石（蓝宝石/托帕石/石榴石/黑碧玺/月光石，各 1 次）；
 * 精选池（2 抽 15）新增：21 绿宝石 -> 执剑之柄（1 次）。
 */
public final class WanderingTraderTrades {
    private WanderingTraderTrades() {}

    public static void onWandererTrades(WandererTradesEvent event) {
        // 池顺序与原版 WANDERING_TRADER_TRADES 一致：0=收购池(6 抽 2)、1=精选池(15 抽 2)、2=杂货池(73 抽 5)
        List<WandererTradesEvent.Pool> pools = event.getPools();
        if (pools.size() < 3) return;

        List<VillagerTrades.ItemListing> generic = pools.get(2).getEntries();
        // 64 绿宝石块 -> 使徒之剑（1 次）
        generic.add((level, entity, random) -> new MerchantOffer(
            new ItemCost(Items.EMERALD_BLOCK, 64),
            new ItemStack(EndReverie.SWORD_OF_APOSTLES.get()),
            1, 1, 0.0F));
        // 1 绿宝石 -> 浓稠药水（2 次）
        generic.add((level, entity, random) -> new MerchantOffer(
            new ItemCost(Items.EMERALD, 1),
            PotionContents.createItemStack(Items.POTION, Potions.THICK),
            2, 1, 0.0F));
        // 2 绿宝石 -> 1 个新增宝石（各 1 次）
        generic.add(emeraldFor(EndReverie.SAPPHIRE.get(), 2, 1));
        generic.add(emeraldFor(EndReverie.TOPAZ.get(), 2, 1));
        generic.add(emeraldFor(EndReverie.GARNET.get(), 2, 1));
        generic.add(emeraldFor(EndReverie.BLACK_TOURMALINE.get(), 2, 1));
        generic.add(emeraldFor(EndReverie.MOONSTONE.get(), 2, 1));

        // 精选池：21 绿宝石 -> 执剑之柄（1 次）
        List<VillagerTrades.ItemListing> rare = pools.get(1).getEntries();
        rare.add(emeraldFor(EndReverie.BOUNDARY_LIGHT_HILT.get(), 21, 1));
    }

    private static VillagerTrades.ItemListing emeraldFor(Item item, int emeraldCost, int maxUses) {
        return (level, entity, random) -> new MerchantOffer(
            new ItemCost(Items.EMERALD, emeraldCost),
            new ItemStack(item),
            maxUses, 1, 0.0F);
    }
}
