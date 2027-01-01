package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 龙炎·终末赭霆裁世「右键地刺 → 左键大范围一刀斩碎（常驻）」的客户端→服务端请求通道。
 * <p>原版 {@code Minecraft.startAttack} 对空气/远处左键挥空时不会发出挥臂包，
 * 只靠 {@code handleAnimate} 会导致「左键按了却没斩」。这里由客户端在左键按下时主动发一个
 * 空载荷请求，服务端 {@link FinalBladeEvents#onCleaveRequest(ServerPlayer)} 做权威校验
 * （是否主手持刀、是否确有待腰斩的地刺），客户端仅负责触发。
 */
public final class FinalBladeNetwork {

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(EndReverie.id("final_blade_cleave"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private FinalBladeNetwork() {}

    public static void register() {
        CHANNEL.addListener(FinalBladeNetwork::onPayload);
    }

    /** 客户端：左键按下且处于右键技能窗口内 → 请求服务端腰斩。 */
    public static void sendCleaveRequest() {
        CHANNEL.send(new FriendlyByteBuf(Unpooled.buffer()), PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        event.getSource().enqueueWork(() -> {
            ServerPlayer player = event.getSource().getSender();
            if (player != null) {
                FinalBladeEvents.onCleaveRequest(player);
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
