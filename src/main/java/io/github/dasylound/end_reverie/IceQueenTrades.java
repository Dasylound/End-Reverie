package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 冰雪女皇的兑换表（共 8 项）：
 * <ul>
 *   <li>正向：360 银锭 / 240 金锭 → 1 冰原之心</li>
 *   <li>逆向：1 冰原之心 → 240 银锭 / 160 金锭（比正向付出少 1/3）</li>
 *   <li>正向：100 银锭 / 80 金锭 → 1 霜降石角</li>
 *   <li>逆向：1 霜降石角 → 75 银锭 / 60 金锭（比正向付出降利 1/4）</li>
 * </ul>
 * 交易不要求物品拿在手上，直接统计玩家整个背包（含副手）后扣除，产出会放进背包，放不下则掉落。
 */
public final class IceQueenTrades {

    public static final class Offer {
        public final Item cost;
        public final int costCount;
        public final Item result;
        public final int resultCount;

        Offer(Item cost, int costCount, Item result, int resultCount) {
            this.cost = cost;
            this.costCount = costCount;
            this.result = result;
            this.resultCount = resultCount;
        }
    }

    /** 顺序与交易界面 8 行按钮一一对应 */
    public static final Offer[] OFFERS = new Offer[] {
        // 冰原之心：正向 360 银 / 240 金；逆向少 1/3 → 240 银 / 160 金
        new Offer(EndReverie.SILVER_INGOT.get(), 360, EndReverie.ICE_HEART.get(), 1),
        new Offer(Items.GOLD_INGOT, 240, EndReverie.ICE_HEART.get(), 1),
        new Offer(EndReverie.ICE_HEART.get(), 1, EndReverie.SILVER_INGOT.get(), 240),
        new Offer(EndReverie.ICE_HEART.get(), 1, Items.GOLD_INGOT, 160),
        // 霜降石角：正向 100 银 / 80 金；逆向降利 1/4 → 75 银 / 60 金
        new Offer(EndReverie.SILVER_INGOT.get(), 100, EndReverie.FROST_HORN.get(), 1),
        new Offer(Items.GOLD_INGOT, 80, EndReverie.FROST_HORN.get(), 1),
        new Offer(EndReverie.FROST_HORN.get(), 1, EndReverie.SILVER_INGOT.get(), 75),
        new Offer(EndReverie.FROST_HORN.get(), 1, Items.GOLD_INGOT, 60),
    };

    private IceQueenTrades() {
    }

    /** 执行第 index 项兑换；材料不足返回 false 并提示玩家 */
    public static boolean execute(Player player, int index) {
        if (index < 0 || index >= OFFERS.length) {
            return false;
        }
        Offer offer = OFFERS[index];
        if (countItem(player, offer.cost) < offer.costCount) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "message.end_reverie.ice_queen.not_enough",
                offer.costCount, new ItemStack(offer.cost).getHoverName()), true);
            return false;
        }
        removeItem(player, offer.cost, offer.costCount);
        giveItem(player, offer.result, offer.resultCount);
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
            "message.end_reverie.ice_queen.traded",
            offer.resultCount, new ItemStack(offer.result).getHoverName()), true);
        if (player.level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.7F, 1.35F);
        }
        return true;
    }

    private static int countItem(Player player, Item item) {
        int total = 0;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void removeItem(Player player, Item item, int count) {
        int remaining = count;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(item)) {
                continue;
            }
            int take = Math.min(remaining, stack.getCount());
            stack.shrink(take);
            remaining -= take;
            if (stack.isEmpty()) {
                inventory.setItem(i, ItemStack.EMPTY);
            }
        }
        inventory.setChanged();
    }

    private static void giveItem(Player player, Item item, int count) {
        int remaining = count;
        int maxStack = new ItemStack(item).getMaxStackSize();
        while (remaining > 0) {
            int n = Math.min(remaining, maxStack);
            // 会优先合并已有堆叠，放不下自动掉落在玩家脚边
            player.getInventory().placeItemBackInInventory(new ItemStack(item, n), true);
            remaining -= n;
        }
    }
}
