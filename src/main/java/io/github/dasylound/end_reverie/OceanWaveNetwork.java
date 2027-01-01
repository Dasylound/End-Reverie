package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 巨浪的客户端→服务端通道：
 * <ul>
 *   <li>{@link #TYPE_CAST}：客户端按下自定义键 / 默认 J 键后请求释放巨浪；</li>
 *   <li>{@link #TYPE_MODE}：同步「右键是否作为巨浪触发键」，供服务端方块/实体交互 Mixin 判定。</li>
 * </ul>
 * 旧版空载荷也按 TYPE_CAST 处理，保持向下兼容。
 */
public final class OceanWaveNetwork {
    private static final byte TYPE_CAST = 0;
    private static final byte TYPE_MODE = 1;

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ocean_wave"))
        .networkProtocolVersion(1)
        .acceptedVersions((status, version) -> true)
        .eventNetworkChannel();

    private OceanWaveNetwork() {}

    public static void register() {
        CHANNEL.addListener(OceanWaveNetwork::onPayload);
    }

    public static boolean isServerSupported() {
        var listener = Minecraft.getInstance().getConnection();
        return listener != null && CHANNEL.isRemotePresent(listener.getConnection());
    }

    /** 客户端：按下巨浪快捷键（自定义键或默认 J）→ 通知服务端释放 */
    public static void sendCast() {
        if (!isServerSupported()) return;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(TYPE_CAST);
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    /** 客户端：同步右键是否归巨浪使用 */
    public static void sendMode(boolean rightClickWave) {
        if (!isServerSupported()) return;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(TYPE_MODE);
        buf.writeBoolean(rightClickWave);
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        FriendlyByteBuf payload = event.getPayload();
        event.getSource().enqueueWork(() -> {
            var player = event.getSource().getSender();
            if (player == null) return;
            if (payload == null || !payload.isReadable()) {
                OceanPactEvents.tryCastFromPacket(player);
                return;
            }
            byte type = payload.readByte();
            if (type == TYPE_CAST) {
                OceanPactEvents.tryCastFromPacket(player);
            } else if (type == TYPE_MODE && payload.isReadable()) {
                OceanPactEvents.setRightClickWaveEnabled(player, payload.readBoolean());
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
