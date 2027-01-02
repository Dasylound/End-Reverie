package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 格式化裁世之刃「右键劈开峡谷裂痕 → 左键天裂灌浆」的客户端→服务端请求通道。
 * <p>与 {@link FinalBladeNetwork} 同样的模式：客户端 {@code startAttack} 时若主手持格式化裁世之刃
 * 就发一个空载荷请求，服务端 {@link FormattedCleaveEvents#onIgniteRequest(ServerPlayer)}
 * 校验「确有已劈成且尚未灌浆的裂痕」后再执行。
 */
public final class FormattedCleaveNetwork {

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(EndReverie.id("formatted_cleave_ignite"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private FormattedCleaveNetwork() {}

    public static void register() {
        CHANNEL.addListener(FormattedCleaveNetwork::onPayload);
    }

    /** 客户端：左键按下且主手持格式化裁世之刃 → 请求服务端天裂灌浆。 */
    public static void sendIgniteRequest() {
        CHANNEL.send(new FriendlyByteBuf(Unpooled.buffer()), PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        event.getSource().enqueueWork(() -> {
            ServerPlayer player = event.getSource().getSender();
            if (player != null) {
                FormattedCleaveEvents.onIgniteRequest(player);
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
