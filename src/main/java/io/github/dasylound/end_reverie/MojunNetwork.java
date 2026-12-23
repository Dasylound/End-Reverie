package io.github.dasylound.end_reverie;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/** 客户端长按攻击状态 -> 服务端（伤害必须在服务端结算）。 */
public final class MojunNetwork {
    private static final SimpleChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_attack"))
        .simpleChannel();

    public record AttackState(boolean active, boolean sprinting) {}

    private MojunNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(AttackState.class, 0)
            .encoder((msg, buf) -> {
                buf.writeBoolean(msg.active());
                buf.writeBoolean(msg.sprinting());
            })
            .decoder(buf -> new AttackState(buf.readBoolean(), buf.readBoolean()))
            .consumerMainThread((msg, ctx) -> MojunCombat.onState(ctx.getSender(), msg))
            .direction(PacketFlow.SERVERBOUND)
            .add();
        CHANNEL.build();
    }

    public static void sendToServer(AttackState state) {
        CHANNEL.send(state, PacketDistributor.SERVER.noArg());
    }
}
