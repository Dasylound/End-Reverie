package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 「恸哭吧，霜天中的小世界。」通知通道：
 * <ul>
 *   <li>C2S 空载荷：客户端检测到左键按下的上升沿且主手持有本武器时发送，
 *       服务端在主线程调用 {@link WeepingFrostCombat#onLeftClick(ServerPlayer)} 结算锁定与落雪。</li>
 *   <li>S2C 载荷（玩家实体 id + 持续 tick）：蓄力冻结成功时服务端广播给施法玩家及
 *       附近所有能看到他的玩家，客户端按实体 id 记录状态，让第一/二/三人称视角下
 *       武器周围都出现环绕旋转的小冰晶。</li>
 * </ul>
 * 右键冰锥与蓄力计时本身完全走原版物品 use / 使用计时，不需要网络包。
 */
public final class WeepingFrostNetwork {

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(EndReverie.id("weeping_frost_click"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private WeepingFrostNetwork() {
    }

    public static void register() {
        CHANNEL.addListener(WeepingFrostNetwork::onPayload);
    }

    /** 客户端：短按左键 → 通知服务端尝试锁定敌人并生成落雪 */
    public static void sendLeftClick() {
        CHANNEL.send(new FriendlyByteBuf(Unpooled.buffer()), PacketDistributor.SERVER.noArg());
    }

    /** 服务端：蓄力冻结成功 → 广播给施法者及追踪该实体的附近玩家，各视角都能看到环绕冰晶。 */
    public static void notifyCharged(ServerPlayer player, int durationTicks) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(player.getId());
        buf.writeVarInt(durationTicks);
        CHANNEL.send(buf, PacketDistributor.TRACKING_ENTITY_AND_SELF.with(player));
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (event.getSource().isServerSide()) {
            // C2S：左键短按（空载荷）
            event.getSource().enqueueWork(() -> {
                ServerPlayer player = event.getSource().getSender();
                if (player != null) {
                    WeepingFrostCombat.onLeftClick(player);
                }
            });
            event.getSource().setPacketHandled(true);
            return;
        }
        if (event.getSource().isClientSide()) {
            // S2C：蓄力完成（玩家 id + 持续 tick）
            FriendlyByteBuf buf = event.getPayload();
            int playerId = buf.readVarInt();
            int durationTicks = buf.readVarInt();
            event.getSource().enqueueWork(() -> WeepingFrostVisualState.onCharged(playerId, durationTicks));
            event.getSource().setPacketHandled(true);
        }
    }
}
