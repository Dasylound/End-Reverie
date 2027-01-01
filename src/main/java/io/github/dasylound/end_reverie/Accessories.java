package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.AccessoryItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 饰品槽（当前为项链槽）的统一入口：读写、佩戴判定与佩戴状态同步。
 *
 * <p>饰品实际存放在玩家装备表的 {@link EquipmentSlot#BODY} 位（原版玩家不使用的身体装备位）：
 * 随玩家存档持久化保存，并可通过 {@code LivingEntity} 的装备接口直接读写。
 * 背包界面的饰品槽通过 {@link AccessoryContainer} 映射到该位；服务端每 tick 比对并广播，
 * 客户端收到同步包后写入对应玩家实体的 BODY 位，供人物身上的饰品渲染层使用。
 */
public final class Accessories {

    /** 饰品槽在 InventoryMenu 中的槽位下标（原版 46 个槽位之后追加的第 47 个）。 */
    public static final int SLOT_INDEX = 46;
    /** 饰品槽在背包界面中的左上角坐标（与原版槽位同一坐标系：相对面板左上角）。 */
    public static final int SLOT_X = 77;
    public static final int SLOT_Y = 44;

    private static final Map<UUID, ItemStack> LAST_SENT = new HashMap<>();

    private Accessories() {}

    public static ItemStack getAccessory(Player player) {
        if (player == null) return ItemStack.EMPTY;
        return player.getItemBySlot(EquipmentSlot.BODY);
    }

    public static void setAccessory(Player player, ItemStack stack) {
        if (player == null) return;
        player.setItemSlot(EquipmentSlot.BODY, stack == null ? ItemStack.EMPTY : stack);
    }

    public static boolean isAccessory(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof AccessoryItem;
    }

    public static boolean isWearing(Player player, Item item) {
        return player != null && item != null && getAccessory(player).is(item);
    }

    public static boolean wearingAmulet(Player player) {
        if (player == null) return false;
        // 不能直接用 EndReverie.CALAMITY_CHILD_AMULET.get()：多人服务器若装的是没有护符的旧版本，
        // 客户端连入时 Forge 会用服务端注册表快照覆盖本地注册表，该注册对象随即变成 not present，
        // 每 tick 的 get() 会抛 NPE 把客户端崩掉。这里改为实时查询物品注册表（服务端没有该物品时
        // 得到空气，视为未佩戴，护符在此服务器不生效但不会崩溃）。
        Item amulet = BuiltInRegistries.ITEM.getValue(EndReverie.id("calamity_child_amulet"));
        return amulet != Items.AIR && isWearing(player, amulet);
    }

    /** 空手：主手与副手都没有物品（与原版「空手右键」的语义一致）。 */
    public static boolean bareHanded(Player player) {
        return player != null && player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty();
    }

    /** 满足灾厄之子护符的施放条件：非旁观者、空手、佩戴护符。 */
    public static boolean canUseAmulet(Player player) {
        return player != null && !player.isSpectator() && bareHanded(player) && wearingAmulet(player);
    }

    // ==================== 事件 ====================

    /** 服务端每 tick 检查饰品是否变化，变化则广播给所有在线玩家（含自己）。 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer player)) return;
        ItemStack current = getAccessory(player);
        ItemStack last = LAST_SENT.get(player.getUUID());
        if (last == null || !ItemStack.matches(last, current)) {
            LAST_SENT.put(player.getUUID(), current.copy());
            AccessoryNetwork.broadcastSync(player, current);
        }
    }

    /** 登录时：把所有人的饰品状态重新广播一遍，新玩家才能看到别人身上的饰品。 */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer joining)) return;
        LAST_SENT.remove(joining.getUUID());
        MinecraftServer server = joining.level().getServer();
        if (server == null) return;
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            AccessoryNetwork.broadcastSync(online, getAccessory(online));
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    /** 重生 / 跨维度：复制饰品，并清除缓存让新实体 id 重新广播。 */
    public static void onClone(PlayerEvent.Clone event) {
        ItemStack original = event.getOriginal().getItemBySlot(EquipmentSlot.BODY);
        if (!original.isEmpty()) {
            event.getEntity().setItemSlot(EquipmentSlot.BODY, original.copy());
        }
        LAST_SENT.remove(event.getEntity().getUUID());
    }
}
