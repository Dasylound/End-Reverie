package io.github.dasylound.end_reverie;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/** 墨均网络：客户端长按状态 -> 服务端；服务端裁决波次（6 个冲刺方向）-> 附近客户端。 */
public final class MojunNetwork {
    private static final SimpleChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_attack"))
        .simpleChannel();

    public record AttackState(boolean active, boolean sprinting) {}

    /** ownerId + 6 组单位方向向量（18 个 float），供客户端播放六剑冲刺。 */
    public record VerdictWave(int ownerId, float[] dirs) {}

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
        CHANNEL.messageBuilder(VerdictWave.class, 1)
            .encoder((msg, buf) -> {
                buf.writeInt(msg.ownerId());
                for (float f : msg.dirs()) buf.writeFloat(f);
            })
            .decoder(buf -> {
                float[] dirs = new float[18];
                int owner = buf.readInt();
                for (int i = 0; i < 18; i++) dirs[i] = buf.readFloat();
                return new VerdictWave(owner, dirs);
            })
            .consumerMainThread((msg, ctx) -> MojunFloatingSwordRenderer.onWave(msg))
            .direction(PacketFlow.CLIENTBOUND)
            .add();
        CHANNEL.build();
    }

    public static void sendToServer(AttackState state) {
        CHANNEL.send(state, PacketDistributor.SERVER.noArg());
    }

    public static void broadcastWave(Entity owner, VerdictWave wave) {
        CHANNEL.send(wave, PacketDistributor.TRACKING_ENTITY_AND_SELF.with(owner));
    }
}
