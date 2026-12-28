package io.github.dasylound.end_reverie;

import java.util.HashMap;
import java.util.Map;

/**
 * 「恸哭吧，霜天中的小世界。」视觉状态（通用侧，不含任何客户端类引用）。
 *
 * <p>服务端蓄力冻结成功时通过 {@link WeepingFrostNetwork} 广播给施法者及附近所有玩家，
 * 各客户端按玩家实体 id 记录「蓄力完成」起止时间；第一人称、第二人称、第三人称
 * 手持渲染时据此在武器周围绘制环绕旋转的小冰晶（持续到本次冻结结束，约 30 秒）。
 */
public final class WeepingFrostVisualState {
    private static final long FADE_IN_NANOS = 220_000_000L;
    private static final long FADE_OUT_NANOS = 450_000_000L;
    private static final long EXTRA_HOLD_NANOS = 250_000_000L;

    private record Charge(long fromNanos, long untilNanos) {}

    private static final Map<Integer, Charge> CHARGED = new HashMap<>();

    private WeepingFrostVisualState() {
    }

    /** 客户端收到蓄力完成通知：记录该玩家环绕冰晶的显示区间（durationTicks 为游戏 tick）。 */
    public static void onCharged(int playerId, int durationTicks) {
        long now = System.nanoTime();
        synchronized (CHARGED) {
            CHARGED.put(playerId, new Charge(now, now + durationTicks * 50_000_000L + EXTRA_HOLD_NANOS));
        }
    }

    /** 环绕冰晶的淡入淡出权重 0..1；玩家不匹配或已结束时为 0。 */
    public static float chargedFade(int playerId, long now) {
        Charge charge;
        synchronized (CHARGED) {
            charge = CHARGED.get(playerId);
        }
        if (charge == null || now < charge.fromNanos() || now >= charge.untilNanos()) {
            return 0.0F;
        }
        float fadeIn = clamp01((now - charge.fromNanos()) / (float) FADE_IN_NANOS);
        float fadeOut = clamp01((charge.untilNanos() - now) / (float) FADE_OUT_NANOS);
        return Math.min(fadeIn, fadeOut);
    }

    /** 指定玩家蓄力完成后经过的时间（秒），用于驱动小冰晶的公转/自转。 */
    public static float chargedSeconds(int playerId, long now) {
        Charge charge;
        synchronized (CHARGED) {
            charge = CHARGED.get(playerId);
        }
        return charge == null ? 0.0F : (now - charge.fromNanos()) / 1_000_000_000.0F;
    }

    public static void clear() {
        synchronized (CHARGED) {
            CHARGED.clear();
        }
    }

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }
}
