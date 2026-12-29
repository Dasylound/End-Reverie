package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 玻璃瓶捕捉末影精灵的客户端 → 服务端网络通道。
 *
 * <p>多人服务器下，末影精灵会以极高移速逃跑，客户端看到的它和服务器上的实际位置存在延迟差；
 * 原版右键交互包会被服务端以「超出 3 格交互距离」为由丢弃，导致贴脸也抓不到。
 * 因此由客户端在右键时发一个携带目标实体 ID 的包（未命中实体时传 -1，由服务端就近查找），
 * 服务端按自身实际位置在放宽后的捕捉半径内判定并完成捕捉。
 */
public final class EnderSpriteCatchNetwork {
    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ender_sprite_catch"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private EnderSpriteCatchNetwork() {}

    public static void register() {
        CHANNEL.addListener(EnderSpriteCatchNetwork::onPayload);
    }

    /** 客户端：targetEntityId >= 0 为客户端射线选中的末影精灵；-1 表示未选中实体，由服务端就近查找 */
    public static void sendToServer(int targetEntityId) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(targetEntityId);
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        FriendlyByteBuf buf = event.getPayload();
        final int targetId;
        try {
            targetId = buf.readVarInt();
        } catch (Exception e) {
            event.getSource().setPacketHandled(true);
            return;
        }
        event.getSource().enqueueWork(() -> {
            ServerPlayer player = event.getSource().getSender();
            if (player != null) {
                EnderSpriteEntity.tryCatchFromPacket(player, targetId);
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
