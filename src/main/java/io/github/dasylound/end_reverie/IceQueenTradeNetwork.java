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
 * 冰雪女王交易界面 → 服务端的兑换请求通道。
 * 载荷：containerId（校验玩家当前仍打开交易界面）+ offer 索引（0..5）。
 * 服务端在 {@link IceQueenTradeMenu#handleOffer} 中统一统计、扣除、发放，防止客户端伪造。
 */
public final class IceQueenTradeNetwork {

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ice_queen_trade"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private IceQueenTradeNetwork() {
    }

    public static void register() {
        CHANNEL.addListener(IceQueenTradeNetwork::onPayload);
    }

    public static void sendToServer(int containerId, int offerIndex) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(containerId);
        buf.writeVarInt(offerIndex);
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) {
            return;
        }
        FriendlyByteBuf buf = event.getPayload();
        final int containerId;
        final int offerIndex;
        try {
            containerId = buf.readVarInt();
            offerIndex = buf.readVarInt();
        } catch (Exception e) {
            event.getSource().setPacketHandled(true);
            return;
        }
        event.getSource().enqueueWork(() -> {
            ServerPlayer player = event.getSource().getSender();
            if (player != null && player.containerMenu.containerId == containerId
                    && player.containerMenu instanceof IceQueenTradeMenu menu) {
                menu.handleOffer(player, offerIndex);
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
