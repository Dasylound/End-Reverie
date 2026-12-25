package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

import java.util.UUID;

/** 墨均网络：客户端长按状态 -> 服务端；服务端裁决波次与御剑飞行状态 -> 附近客户端。 */
public final class MojunNetwork {
    private static final int SWORDS = 3;
    private static final SimpleChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_attack"))
        .simpleChannel();

    public record AttackState(boolean active, boolean sprinting) {}

    /** ownerId + 3 组方向向量 + 3 个目标实体 ID + 3 个入刺侧角。 */
    public record VerdictWave(int ownerId, float[] dirs, int[] targetIds, float[] angles) {}

    /** 御剑飞行状态同步：按 UUID（跨客户端/服务端稳定）广播给附近玩家（含本人）。 */
    public record FlightState(UUID playerId, boolean flying) {}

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
                for (int id : msg.targetIds()) buf.writeInt(id);
                for (float a : msg.angles()) buf.writeFloat(a);
            })
            .decoder(buf -> {
                int owner = buf.readInt();
                float[] dirs = new float[SWORDS * 3];
                for (int i = 0; i < SWORDS * 3; i++) dirs[i] = buf.readFloat();
                int[] ids = new int[SWORDS];
                for (int i = 0; i < SWORDS; i++) ids[i] = buf.readInt();
                float[] angles = new float[SWORDS];
                for (int i = 0; i < SWORDS; i++) angles[i] = buf.readFloat();
                return new VerdictWave(owner, dirs, ids, angles);
            })
            .consumerMainThread((msg, ctx) -> {
                MojunFloatingSwordRenderer.onWave(msg);
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.player.getId() == msg.ownerId()) {
                    MojunClientAnimation.onVerdictWave();
                }
            })
            .direction(PacketFlow.CLIENTBOUND)
            .add();
        CHANNEL.messageBuilder(FlightState.class, 2)
            .encoder((msg, buf) -> {
                buf.writeUUID(msg.playerId());
                buf.writeBoolean(msg.flying());
            })
            .decoder(buf -> new FlightState(buf.readUUID(), buf.readBoolean()))
            .consumerMainThread((msg, ctx) -> MojunFlightVisual.onFlightState(msg))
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

    public static void broadcastFlight(ServerPlayer player, boolean flying) {
        CHANNEL.send(new FlightState(player.getUUID(), flying),
            PacketDistributor.TRACKING_ENTITY_AND_SELF.with(player));
    }
}
