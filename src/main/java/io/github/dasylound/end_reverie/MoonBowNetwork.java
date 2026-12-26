package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 蟾宫望月夺云的左键钩锁通道：左键空挥/点方块/攻击实体在客户端发出信号，
 * 服务端统一裁决取消固定或发射钩锁箭（联机两侧版本一致）。
 */
public final class MoonBowNetwork {
    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "moon_bow"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private MoonBowNetwork() {}

    public static void register() {
        CHANNEL.addListener(MoonBowNetwork::onPayload);
    }

    public static void sendToServer() {
        CHANNEL.send(new FriendlyByteBuf(Unpooled.buffer()), PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        event.getSource().enqueueWork(() -> {
            if (event.getSource().getSender() != null) {
                MoonBowEvents.handleLeftClick(event.getSource().getSender());
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
