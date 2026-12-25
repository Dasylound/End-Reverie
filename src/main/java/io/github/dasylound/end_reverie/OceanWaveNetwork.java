package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 空手右键空气时，服务端不会收到 useItem 包（ServerGamePacketListenerImpl.handleUseItem
 * 对空 Stack 直接 return），而 RightClickEmpty 只在客户端 post。
 * 因此由客户端发一个空载荷到服务端，服务端再统一做契约判定并掀起巨浪。
 */
public final class OceanWaveNetwork {
    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "ocean_wave"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private OceanWaveNetwork() {}

    public static void register() {
        CHANNEL.addListener(OceanWaveNetwork::onPayload);
    }

    /** 客户端：空手右键空气 → 通知服务端 */
    public static void sendToServer() {
        System.out.println("[OceanWave] client right-click empty, sending packet");
        CHANNEL.send(new FriendlyByteBuf(Unpooled.buffer()), PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        event.getSource().enqueueWork(() -> {
            OceanPactEvents.tryCastFromPacket(event.getSource().getSender());
        });
        event.getSource().setPacketHandled(true);
    }
}
