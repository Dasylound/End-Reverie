package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 冰原皇冠召唤暴风雪的网络通道：潜行 + 空手右键空气时，服务端收不到 useItem 包
 * （空手对空气右键只在客户端 post RightClickEmpty），因此由客户端发一个空载荷通知服务端施放。
 * 指向方块的右键走 {@code PlayerInteractEvent.RightClickBlock}（服务端直接处理），不经过本通道。
 */
public final class IceCrownNetwork {

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(EndReverie.id("ice_crown_cast"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private IceCrownNetwork() {}

    public static void register() {
        CHANNEL.addListener(IceCrownNetwork::onPayload);
    }

    /** 客户端：潜行 + 空手右键空气 → 通知服务端尝试召唤暴风雪 */
    public static void sendToServer() {
        CHANNEL.send(new FriendlyByteBuf(Unpooled.buffer()), PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) {
            return;
        }
        event.getSource().enqueueWork(() -> {
            ServerPlayer player = event.getSource().getSender();
            if (player != null) {
                IceCastleGuardEvents.tryCastBlizzard(player);
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
