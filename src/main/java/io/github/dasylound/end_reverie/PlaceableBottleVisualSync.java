package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 可放置瓶子视觉状态的专用同步通道。
 *
 * <p>原版方块实体更新包在「放置 → 立刻打碎 → 重放」这类同 tick 交互里可能先于客户端方块实体
 * 创建而到达并被丢弃，客户端只会留下一个空 BE（只画玻璃棱框，看不到液体）。这里在放置后延迟
 * 2 tick、等客户端 BE 已经建立，再把液体颜色与内容标记直接写入客户端 BE，保证重放也能显示液体。
 */
public final class PlaceableBottleVisualSync {

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(EndReverie.id("placed_bottle_visual"))
        .networkProtocolVersion(2)
        .eventNetworkChannel();

    private static final class Pending {
        final ServerLevel level;
        final BlockPos pos;
        final int rgb;
        final int accentRgb;
        final int style;
        final boolean hasLiquid;
        final boolean hasLabel;
        final boolean hasSprite;
        final float yaw;
        int ticksLeft = 2;

        Pending(ServerLevel level, BlockPos pos, PlaceableBottleBlockEntity be) {
            this.level = level;
            this.pos = pos;
            this.rgb = be.visualRgb;
            this.accentRgb = be.visualAccentRgb;
            this.style = be.visualStyle;
            this.hasLiquid = be.visualHasLiquid;
            this.hasLabel = be.visualHasLabel;
            this.hasSprite = be.visualHasSprite;
            this.yaw = be.yaw;
        }
    }

    private static final List<Pending> PENDING = new ArrayList<>();

    private PlaceableBottleVisualSync() {}

    public static void register() {
        CHANNEL.addListener(PlaceableBottleVisualSync::onPayload);
        TickEvent.ServerTickEvent.Post.BUS.addListener(PlaceableBottleVisualSync::onServerTick);
    }

    /** 服务端：瓶子放置成功后排队，延迟 2 tick 向追踪该区块的客户端补发视觉状态。 */
    public static void schedule(ServerLevel level, BlockPos pos, PlaceableBottleBlockEntity be) {
        PENDING.add(new Pending(level, pos, be));
    }

    private static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        Iterator<Pending> it = PENDING.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (!(p.level.getBlockEntity(p.pos) instanceof PlaceableBottleBlockEntity)) {
                it.remove();
                continue;
            }
            if (--p.ticksLeft > 0) continue;
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeBlockPos(p.pos);
            buf.writeInt(p.rgb);
            buf.writeInt(p.accentRgb);
            buf.writeInt(p.style);
            buf.writeBoolean(p.hasLiquid);
            buf.writeBoolean(p.hasLabel);
            buf.writeBoolean(p.hasSprite);
            buf.writeFloat(p.yaw);
            CHANNEL.send(buf, PacketDistributor.TRACKING_CHUNK.with(p.level.getChunkAt(p.pos)));
            it.remove();
        }
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isClientSide()) return;
        FriendlyByteBuf buf = event.getPayload();
        BlockPos pos = buf.readBlockPos();
        int rgb = buf.readInt();
        int accentRgb = buf.readInt();
        int style = buf.readInt();
        boolean hasLiquid = buf.readBoolean();
        boolean hasLabel = buf.readBoolean();
        boolean hasSprite = buf.readBoolean();
        float yaw = buf.readFloat();
        event.getSource().enqueueWork(() -> {
            if (Minecraft.getInstance().level == null) return;
            if (Minecraft.getInstance().level.getBlockEntity(pos) instanceof PlaceableBottleBlockEntity be) {
                be.visualSynced = true;
                be.visualRgb = rgb;
                be.visualAccentRgb = accentRgb;
                be.visualStyle = style;
                be.visualHasLiquid = hasLiquid;
                be.visualHasLabel = hasLabel;
                be.visualHasSprite = hasSprite;
                be.yaw = yaw;
                be.setChanged();
            }
        });
        event.getSource().setPacketHandled(true);
    }
}
