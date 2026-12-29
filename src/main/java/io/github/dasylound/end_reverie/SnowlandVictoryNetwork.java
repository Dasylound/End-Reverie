package io.github.dasylound.end_reverie;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/**
 * 「雪国胜利之剑」网络通道：
 * 客户端检测到左键按下的上升沿（主手持有本武器，或剑灵实体正处于激活状态）时，
 * 发送空载荷信号给服务端，由 {@link SnowlandVictoryCombat#toggle(ServerPlayer)}
 * 召出 / 收回浮空剑灵。
 *
 * <p>右键光炮与剑灵横扫走原版物品 {@code use} 入口；剑灵的位置、状态与锁定目标
 * 全部由 {@link SnowlandVictorySwordEntity} 的同步数据自动下发给附近客户端。
 */
public final class SnowlandVictoryNetwork {
    private static final SimpleChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "snowland_victory_sword"))
        .simpleChannel();

    public record Toggle() {
    }

    private static boolean registered;

    private SnowlandVictoryNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.messageBuilder(Toggle.class, 0)
            .encoder((msg, buf) -> {
            })
            .decoder(buf -> new Toggle())
            .consumerMainThread((msg, ctx) -> {
                ServerPlayer player = ctx.getSender();
                if (player != null) {
                    SnowlandVictoryCombat.toggle(player);
                }
            })
            .direction(PacketFlow.SERVERBOUND)
            .add();
        CHANNEL.build();
    }

    /** 客户端左键上升沿：请求切换剑灵状态。 */
    public static void sendToggle() {
        CHANNEL.send(new Toggle(), PacketDistributor.SERVER.noArg());
    }
}
