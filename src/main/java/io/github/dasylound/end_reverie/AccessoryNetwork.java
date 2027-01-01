package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.AccessoryItem;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 饰品相关网络通道（end_reverie:accessory）：
 * <ul>
 *   <li>C2S ACTION：客户端在「空手 + 佩戴护符」时检测到左/右键按下的上升沿，
 *       通知服务端结算横向/纵向斩击；</li>
 *   <li>C2S SET：创造模式物品栏界面里点击饰品槽后，客户端把槽位当前内容同步给服务端
 *       （创造模式的槽位同步包只接受 1..45 号槽，覆盖不到追加的饰品槽）；</li>
 *   <li>S2C SYNC：服务端广播某玩家饰品槽内容（实体 id + 饰品物品 id），
 *       客户端写入对应玩家实体的 BODY 装备位，供人物身上的饰品渲染与本地输入判定使用。</li>
 * </ul>
 */
public final class AccessoryNetwork {

    private static final byte TYPE_ACTION = 0;
    private static final byte TYPE_SYNC = 1;
    private static final byte TYPE_SET = 2;
    /** 服务端 → 所有客户端：斩击命中 / 击杀生物的视觉特效（命中特效 + 一分为二死亡）。 */
    private static final byte TYPE_FX = 3;
    /** C2S：银质电池充电/开界面意图（客户端取消原版右键后显式声明，见 SilverBatteryCharging）。 */
    private static final byte TYPE_CHARGE = 4;
    /** S2C：告知客户端服务端支持 TYPE_CHARGE（登入时发送）。 */
    private static final byte TYPE_SUPPORT = 5;
    /** 右键：纵向斩击 */
    public static final byte ACTION_VERTICAL = 0;
    /** 左键：横向斩击 */
    public static final byte ACTION_HORIZONTAL = 1;

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(EndReverie.id("accessory"))
        .networkProtocolVersion(1)
        // 宽容握手：对端没有本通道（服务器未装含此通道的版本，或原版服务器）或通道协议版本不同时仍允许连接，
        // 否则客户端会被 "Connection closed - mismatched mod channel list" 直接踢出。
        // 对端确实不支持时，下面的发送方法会跳过发包：功能在那种服务器上不生效，但能正常进服游玩。
        .acceptedVersions((status, version) -> true)
        .eventNetworkChannel();

    private AccessoryNetwork() {}

    /** 当前客户端所连的服务器是否注册了本通道（对原版服 / 未装含此通道版本的服务器返回 false）。 */
    public static boolean isServerSupported() {
        var listener = Minecraft.getInstance().getConnection();
        return listener != null && CHANNEL.isRemotePresent(listener.getConnection());
    }

    public static void register() {
        CHANNEL.addListener(AccessoryNetwork::onPayload);
    }

    /** 客户端 → 服务端：请求释放一次斩击。 */
    public static void sendAction(byte action) {
        if (!isServerSupported()) return;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(TYPE_ACTION);
        buf.writeByte(action);
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    /** 客户端 → 服务端：创造模式下将饰品槽当前内容提交给服务端（空槽发 present=false）。 */
    public static void sendSet(ItemStack stack) {
        if (!isServerSupported()) return;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(TYPE_SET);
        boolean present = !stack.isEmpty() && stack.getItem() instanceof AccessoryItem;
        buf.writeBoolean(present);
        if (present) {
            buf.writeUtf(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    // ==================== 银质电池充电意图 ====================

    /** 客户端本地：当前服务器是否支持 TYPE_CHARGE（登入时由 TYPE_SUPPORT 同步）。 */
    private static volatile boolean chargeSupported;

    /** 客户端用：当前服务器是否支持电池充电意图消息。 */
    public static boolean isChargeSupported() {
        return chargeSupported;
    }

    /** 客户端离开世界时复位（下次登入会重新收到 TYPE_SUPPORT）。 */
    public static void resetChargeSupport() {
        chargeSupported = false;
    }

    /** 客户端 → 服务端：银质电池意图（mode=0 充电带方块坐标；mode=1 打开界面）。 */
    public static void sendBatteryIntent(byte mode, BlockPos pos) {
        if (!isServerSupported() || !chargeSupported) return;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(TYPE_CHARGE);
        buf.writeByte(mode);
        if (mode == SilverBatteryCharging.MODE_CHARGE) {
            buf.writeBlockPos(pos);
        }
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    /** 服务端 → 客户端：告知本服务器支持电池充电意图（玩家登入时发送）。 */
    public static void sendChargeSupport(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;
        Connection connection = player.connection.getConnection();
        if (!CHANNEL.isRemotePresent(connection)) return;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(TYPE_SUPPORT);
        buf.writeBoolean(true);
        CHANNEL.send(buf, connection);
    }

    /**
     * 服务端 → 所有客户端：斩击命中某生物时的特效。
     *
     * @param target  被斩击命中的生物
     * @param action  斩击类型（{@link #ACTION_VERTICAL} / {@link #ACTION_HORIZONTAL}）
     * @param sliced  这一击是否击杀了目标（击杀时客户端播放「一分为二」死亡）
     * @param fwd     斩击水平朝向（单位向量，y 忽略）
     * @param right   斩击水平右方向（单位向量，y 忽略；纵斩剖切面的法线）
     */
    public static void sendSlashFx(LivingEntity target, byte action, boolean sliced, Vec3 fwd, Vec3 right) {
        MinecraftServer server = target.level().getServer();
        if (server == null) return;
        // 只发给注册了本通道的连接（没装含此通道版本的客户端不会收到，也不会因此掉线）
        for (ServerPlayer receiver : server.getPlayerList().getPlayers()) {
            Connection connection = receiver.connection.getConnection();
            if (!CHANNEL.isRemotePresent(connection)) continue;
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeByte(TYPE_FX);
            buf.writeVarInt(target.getId());
            buf.writeByte(action);
            buf.writeBoolean(sliced);
            buf.writeFloat((float) fwd.x);
            buf.writeFloat((float) fwd.z);
            buf.writeFloat((float) right.x);
            buf.writeFloat((float) right.z);
            CHANNEL.send(buf, connection);
        }
    }

    /** 服务端 → 所有客户端：同步某玩家当前佩戴的饰品（空槽发 present=false）。 */
    public static void broadcastSync(ServerPlayer player, ItemStack stack) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return;
        boolean present = !stack.isEmpty() && stack.getItem() instanceof AccessoryItem;
        String itemId = present ? BuiltInRegistries.ITEM.getKey(stack.getItem()).toString() : null;
        for (ServerPlayer receiver : server.getPlayerList().getPlayers()) {
            Connection connection = receiver.connection.getConnection();
            if (!CHANNEL.isRemotePresent(connection)) continue;
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeByte(TYPE_SYNC);
            buf.writeVarInt(player.getId());
            buf.writeBoolean(present);
            if (present) {
                buf.writeUtf(itemId);
            }
            CHANNEL.send(buf, connection);
        }
    }

    private static void onPayload(CustomPayloadEvent event) {
        FriendlyByteBuf buf = event.getPayload();
        if (event.getSource().isServerSide()) {
            if (buf.readableBytes() < 1) {
                event.getSource().setPacketHandled(true);
                return;
            }
            byte type = buf.readByte();
            if (type == TYPE_FX) {
                event.getSource().setPacketHandled(true);
                return;
            }
            if (buf.readableBytes() < 1) {
                event.getSource().setPacketHandled(true);
                return;
            }
            if (type == TYPE_ACTION) {
                byte action = buf.readByte();
                event.getSource().enqueueWork(() -> {
                    ServerPlayer player = event.getSource().getSender();
                    if (player != null) {
                        CalamityAmuletCombat.trySlash(player, action);
                    }
                });
            } else if (type == TYPE_SET) {
                boolean present = buf.readBoolean();
                Identifier itemId = present ? Identifier.tryParse(buf.readUtf()) : null;
                event.getSource().enqueueWork(() -> {
                    ServerPlayer player = event.getSource().getSender();
                    // 与创造模式槽位包同样的门槛：只有拥有无限材料的玩家才能直接改写槽位
                    if (player != null && player.hasInfiniteMaterials()) {
                        applyServerSet(player, itemId);
                    }
                });
            } else if (type == TYPE_CHARGE) {
                byte mode = buf.readByte();
                BlockPos pos = mode == SilverBatteryCharging.MODE_CHARGE ? buf.readBlockPos() : null;
                event.getSource().enqueueWork(() -> {
                    ServerPlayer player = event.getSource().getSender();
                    if (player != null) {
                        SilverBatteryCharging.onIntent(player, mode, pos);
                    }
                });
            }
            event.getSource().setPacketHandled(true);
            return;
        }
        if (event.getSource().isClientSide()) {
            byte type = buf.readByte();
            if (type == TYPE_SYNC) {
                int entityId = buf.readVarInt();
                boolean present = buf.readBoolean();
                Identifier itemId = present ? Identifier.tryParse(buf.readUtf()) : null;
                event.getSource().enqueueWork(() -> applyClientSync(entityId, itemId));
            } else if (type == TYPE_FX) {
                int entityId = buf.readVarInt();
                byte action = buf.readByte();
                boolean sliced = buf.readBoolean();
                float fwdX = buf.readFloat();
                float fwdZ = buf.readFloat();
                float rightX = buf.readFloat();
                float rightZ = buf.readFloat();
                event.getSource().enqueueWork(() ->
                    CalamitySlashFx.onSlashFx(entityId, action, sliced, fwdX, fwdZ, rightX, rightZ));
            } else if (type == TYPE_SUPPORT) {
                boolean supported = buf.readBoolean();
                event.getSource().enqueueWork(() -> chargeSupported = supported);
            }
            event.getSource().setPacketHandled(true);
        }
    }

    /** 服务端：按创造模式饰品槽内容写入玩家 BODY 位（只接受空槽或项链类饰品）。 */
    private static void applyServerSet(Player player, Identifier itemId) {
        ItemStack stack = ItemStack.EMPTY;
        if (itemId != null) {
            Item item = BuiltInRegistries.ITEM.getValue(itemId);
            if (item instanceof AccessoryItem accessory && accessory.getAccessoryType() == AccessoryType.NECKLACE) {
                stack = new ItemStack(item);
            }
        }
        Accessories.setAccessory(player, stack);
    }

    private static void applyClientSync(int entityId, Identifier itemId) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Entity entity = level.getEntity(entityId);
        if (!(entity instanceof Player player)) return;
        ItemStack stack = ItemStack.EMPTY;
        if (itemId != null) {
            Item item = BuiltInRegistries.ITEM.getValue(itemId);
            if (item instanceof AccessoryItem) {
                stack = new ItemStack(item);
            }
        }
        player.setItemSlot(EquipmentSlot.BODY, stack);
    }
}
