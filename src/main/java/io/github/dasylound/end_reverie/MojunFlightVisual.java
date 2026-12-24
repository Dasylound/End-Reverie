package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 墨均御剑飞行的客户端视觉：不再渲染脚下飞剑或隐藏手持剑，
 * 仅在脚下升腾起白色粒子表示腾空；翼剑、抚剑动画、裁决穿刺等原有特效完全不受影响。
 * 飞行状态由服务端按 UUID 广播，并用本机 abilities 兜底，因此旁观者视角同样能看到粒子。
 */
public final class MojunFlightVisual {
    /** 起飞瞬间的白雾爆发窗口。 */
    private static final long TAKEOFF_BURST_NANOS = 250_000_000L;
    /** 白色升腾尘粒：尺寸偏小，避免糊成一团雾遮住人物。 */
    private static final DustParticleOptions ASCEND_DUST = new DustParticleOptions(0xF4F7FF, 0.55F);

    private record Mark(boolean flying, long changedAt) {}

    /** 按 UUID 索引，避免客户端/服务端实体 ID 不一致导致标记被误清。 */
    private static final Map<UUID, Mark> MARKS = new HashMap<>();

    private MojunFlightVisual() {}

    public static void onFlightState(MojunNetwork.FlightState msg) {
        // 服务端每 20 tick 续报一次，只有状态真正变化时才重置过渡时间
        Mark prev = MARKS.get(msg.playerId());
        if (prev == null || prev.flying() != msg.flying()) {
            MARKS.put(msg.playerId(), new Mark(msg.flying(), System.nanoTime()));
        }
    }

    public static boolean isFlying(Player player) {
        // 本机兜底：原版 abilities.flying 一定同步到客户端，不依赖自定义包与实体 ID
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && !player.getAbilities().instabuild
            && player.getAbilities().flying
            && (player.getMainHandItem().getItem() instanceof MojunItem
                || player.getOffhandItem().getItem() instanceof MojunItem)) {
            return true;
        }
        Mark mark = MARKS.get(player.getUUID());
        return mark != null && mark.flying();
    }

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            MARKS.clear();
            return;
        }
        long now = System.nanoTime();
        MARKS.entrySet().removeIf(e ->
            level.getPlayerByUUID(e.getKey()) == null
                || (!e.getValue().flying() && now - e.getValue().changedAt() >= TAKEOFF_BURST_NANOS));

        boolean idleTick = level.getGameTime() % 2 == 0;
        for (Player player : level.players()) {
            if (!isFlying(player)) continue;
            Mark mark = MARKS.get(player.getUUID());
            boolean takeoff = mark != null && mark.flying()
                && now - mark.changedAt() < TAKEOFF_BURST_NANOS;
            // 起飞瞬间一簇白雾托起，飞行中脚下持续少量升腾
            int count = takeoff ? 6 : (idleTick ? 2 : 0);
            spawnAscending(level, player, count);
        }
    }

    /** 从脚底小范围随机撒出竖直上升的白色粒子，不做任何拖尾。 */
    private static void spawnAscending(ClientLevel level, Player player, int count) {
        for (int i = 0; i < count; i++) {
            double angle = Math.random() * Math.PI * 2.0;
            double radius = Math.sqrt(Math.random()) * 0.38;
            level.addParticle(ASCEND_DUST,
                player.getX() + Math.cos(angle) * radius,
                player.getY() - 0.05 + Math.random() * 0.10,
                player.getZ() + Math.sin(angle) * radius,
                (Math.random() - 0.5) * 0.02,
                0.06 + Math.random() * 0.05,
                (Math.random() - 0.5) * 0.02);
        }
    }
}
