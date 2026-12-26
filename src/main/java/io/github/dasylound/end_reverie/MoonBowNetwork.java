package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 蟾宫望月夺云的输入通道：客户端左键 / 跳跃按键边沿发给服务端裁决。
 * mode 0 = 左键（发射钩锁箭或取消固定）；mode 1 = 跳跃（脱离钩锁固定并起跳）。
 */
public final class MoonBowNetwork {
    public static final int MODE_LEFT_CLICK = 0;
    public static final int MODE_JUMP = 1;

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "moon_bow"))
        .networkProtocolVersion(2)
        .eventNetworkChannel();

    private MoonBowNetwork() {}

    public static void register() {
        CHANNEL.addListener(MoonBowNetwork::onPayload);
    }

    public static void sendToServer(int mode) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(mode);
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        int mode = event.getPayload().readByte();
        event.getSource().enqueueWork(() -> {
            if (event.getSource().getSender() != null) {
                MoonBowEvents.handleInput(event.getSource().getSender(), mode);
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
