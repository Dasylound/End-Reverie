package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 枯木龙吟砸地时的相机震动通道：服务端按距离下发强度与时长，
 * 客户端在 Forge 相机角度事件里叠加高频衰减抖动，不改动玩家位置，联机安全。
 */
public final class WitheredShakeNetwork {

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "withered_shake"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private static long endNanos = 0L;
    private static long durationNanos = 1L;
    private static float peak = 0.0F;

    private WitheredShakeNetwork() {}

    public static void register() {
        CHANNEL.addListener(WitheredShakeNetwork::onPayload);
    }

    /** 对落点半径内的玩家广播震动。 */
    public static void broadcast(ServerLevel level, Vec3 pos, double radius, float strength, int ticks) {
        double r2 = radius * radius;
        for (ServerPlayer player : level.players()) {
            if (player.position().distanceToSqr(pos) <= r2) {
                sendTo(player, strength, ticks);
            }
        }
    }

    public static void sendTo(ServerPlayer player, float strength, int ticks) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeFloat(strength);
        buf.writeVarInt(ticks);
        CHANNEL.send(buf, PacketDistributor.PLAYER.with(player));
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (event.getSource().isServerSide()) return;
        float strength = event.getPayload().readFloat();
        int ticks = event.getPayload().readVarInt();
        event.getSource().enqueueWork(() -> startShake(strength, ticks));
        event.getSource().setPacketHandled(true);
    }

    private static void startShake(float strength, int ticks) {
        long now = System.nanoTime();
        long dur = Math.max(1L, (long) ticks * 50_000_000L);
        if (now < endNanos && strength <= peak) {
            endNanos = Math.max(endNanos, now + dur);
        } else {
            peak = strength;
            durationNanos = dur;
            endNanos = now + dur;
        }
    }

    /** 每帧相机角度叠加高频衰减抖动：明显有震感，但不遮挡视野、不干扰操作。 */
    public static void applyCameraShake(ViewportEvent.ComputeCameraAngles event) {
        long now = System.nanoTime();
        if (now >= endNanos) return;
        float k = (float) ((endNanos - now) / (double) Math.max(1L, durationNanos));
        float amp = peak * k * k;
        double t = now * 1.0E-9D;
        event.setYaw(event.getYaw() + (float) (Math.sin(t * 58.0D) * amp * 1.8D));
        event.setPitch(event.getPitch() + (float) (Math.cos(t * 43.0D) * amp * 1.2D));
        event.setRoll(event.getRoll() + (float) (Math.sin(t * 71.0D + 1.1D) * amp * 3.5D));
    }
}
