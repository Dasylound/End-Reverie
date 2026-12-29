package io.github.dasylound.end_reverie;

import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.EventNetworkChannel;
import net.minecraftforge.network.PacketDistributor;

/**
 * 终焉末地权杖输入通道：把客户端按键边沿交给服务端裁决。
 * 0 = 右键按下（光束开始）；1 = 按住心跳；2 = 右键松开（光束立即消失）；
 * 3 = 左键按下（瞬移 / 下蹲标记 / 下蹲空挥召回）。
 * 心跳每 4 tick 续报一次，同时是光束自愈信号；服务端留 3 秒宽限，正常长按光束无限常驻。
 */
public final class EndermanStaffNetwork {

    public static final int MODE_BEAM_START = 0;
    public static final int MODE_BEAM_HEARTBEAT = 1;
    public static final int MODE_BEAM_STOP = 2;
    public static final int MODE_LEFT_CLICK = 3;

    public static final EventNetworkChannel CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(EndReverie.MODID, "enderman_staff"))
        .networkProtocolVersion(1)
        .eventNetworkChannel();

    private static boolean beamWasDown = false;
    private static boolean attackWasDown = false;
    private static int heartbeat = 0;
    /** 松开宽限：吃掉单帧按键抖动，避免长按时误发 STOP 让光柱闪一下。 */
    private static int releaseGrace = 0;

    private EndermanStaffNetwork() {}

    /** 客户端是否正按住右键放光束；长矛姿态与杖首粒子都以此为准。 */
    public static boolean isBeamHeld() {
        return beamWasDown;
    }

    public static void register() {
        CHANNEL.addListener(EndermanStaffNetwork::onPayload);
    }

    public static void sendToServer(int mode) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(mode);
        CHANNEL.send(buf, PacketDistributor.SERVER.noArg());
    }

    private static void onPayload(CustomPayloadEvent event) {
        if (!event.getSource().isServerSide()) return;
        int mode = event.getPayload().readByte();
        event.getSource().enqueueWork(() -> {
            ServerPlayer player = event.getSource().getSender();
            if (player != null) EndermanStaffEvents.handleInput(player, mode);
        });
        event.getSource().setPacketHandled(true);
    }

    /** 客户端逐 tick 检测按键边沿；只在手持权杖时发右键信号。 */
    public static void onClientPostTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            if (beamWasDown) {
                beamWasDown = false;
                sendToServer(MODE_BEAM_STOP);
            }
            attackWasDown = false;
            heartbeat = 0;
            releaseGrace = 0;
            return;
        }
        boolean holdsStaff = mc.player.getMainHandItem().is(EndReverie.ENDMAN_STAFF.get())
            || mc.player.getOffhandItem().is(EndReverie.ENDMAN_STAFF.get());

        // 右键：按下沿 / 松开沿 / 按住心跳（下蹲右键是召唤，不放光束；开菜单或死亡立即收束）
        boolean down = holdsStaff && mc.player.isAlive() && !mc.player.isShiftKeyDown()
            && mc.options.keyUse.isDown() && mc.screen == null;
        if (down && !beamWasDown) {
            sendToServer(MODE_BEAM_START);
            heartbeat = 0;
            releaseGrace = 0;
        } else if (!down && beamWasDown) {
            if (++releaseGrace >= 2) {
                sendToServer(MODE_BEAM_STOP);
                heartbeat = 0;
                releaseGrace = 0;
                beamWasDown = false;
            }
        } else if (down && ++heartbeat >= 4) {
            heartbeat = 0;
            sendToServer(MODE_BEAM_HEARTBEAT);
        }
        if (down) {
            beamWasDown = true;
            releaseGrace = 0;
        }

        // 左键：按下沿（覆盖点实体 / 点方块 / 点空气三种情况）
        boolean attack = mc.options.keyAttack.isDown();
        if (attack && !attackWasDown && EndermanStaffEvents.isCarrier(mc.player)) {
            sendToServer(MODE_LEFT_CLICK);
        }
        attackWasDown = attack;
    }
}
