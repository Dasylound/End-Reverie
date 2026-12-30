package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/**
 * 客户端逻辑：
 * <ul>
 *   <li>主手持有「恸哭吧，霜天中的小世界。」时，左键（攻击键）按下的上升沿
 *       发一次 {@link WeepingFrostNetwork#sendLeftClick()}；</li>
 *   <li>检测原版挥手（{@code swingTime} 上升，左键攻击或右键施放冰锥都会触发）启动攻击动画计时；</li>
 *   <li>长按右键蓄力期间（0~1.5 秒）在武器周围持续生成冰蓝色雾气粒子，锚点取
 *       {@link WeepingFrostHandRender#mistAnchor} 每帧记录的手持武器真实位置，越接近蓄满雾气越浓。</li>
 * </ul>
 * 武器模型本身的绘制与部件动画（中央方块自转、小方块公转、蓄力完成后的环绕冰晶）由
 * {@link WeepingFrostHandRender} 在物品渲染阶段完成。
 */
public final class WeepingFrostClient {
    /** 攻击时手持旋转动画总时长（秒）。 */
    public static final float ATTACK_VISUAL_SECONDS = 0.75F;

    private static final DustParticleOptions MIST_BLUE = new DustParticleOptions(0x8FDDF5, 1.9F);
    private static final DustParticleOptions MIST_PALE = new DustParticleOptions(0xD8F6FF, 1.15F);
    private static final DustParticleOptions MIST_DEEP = new DustParticleOptions(0x4FB8E8, 2.4F);

    private static boolean attackWasDown;
    private static int lastSwingTime;
    private static long attackStartNanos = -1L;

    private WeepingFrostClient() {
    }

    /** 当前攻击动画进度 0..1；未在攻击动画中返回 -1。 */
    public static float attackProgress(long nowNanos) {
        if (attackStartNanos < 0L) {
            return -1.0F;
        }
        float p = (nowNanos - attackStartNanos) / (ATTACK_VISUAL_SECONDS * 1_000_000_000.0F);
        if (p < 0.0F || p >= 1.0F) {
            attackStartNanos = -1L;
            return -1.0F;
        }
        return p;
    }

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            attackWasDown = false;
            lastSwingTime = 0;
            attackStartNanos = -1L;
            return;
        }

        boolean holding = player.getMainHandItem().getItem() instanceof WeepingFrostItem;
        if (holding) {
            int swing = player.swingTime;
            // 左键攻击 / 服务端广播的挥手：swingTime 会在挥手瞬间跳到峰值，随后逐 tick 递减
            if (swing > 0 && swing > lastSwingTime) {
                attackStartNanos = System.nanoTime();
            }
            lastSwingTime = swing;
        } else {
            lastSwingTime = 0;
            attackStartNanos = -1L;
        }

        boolean down = holding && mc.screen == null && mc.options.keyAttack.isDown();
        if (down && !attackWasDown) {
            WeepingFrostNetwork.sendLeftClick();
        }
        attackWasDown = down;

        // 长按蓄力中：武器周围环绕冰蓝色雾气
        if (holding && mc.level != null && player.isUsingItem()
            && player.getUseItem().getItem() instanceof WeepingFrostItem) {
            int used = player.getUseItem().getUseDuration(player) - player.getUseItemRemainingTicks();
            if (used > 0 && used < WeepingFrostItem.CHARGE_TICKS) {
                spawnChargeMist(mc.level, player, used);
            }
        }
    }

    /**
     * 以手持武器的实际位置为圆心生成冰蓝色雾气：一圈绕武器打旋的蓝色/浅蓝尘雾，
     * 越接近蓄满粒子越多、半径略收拢；再叠加上升的白色雾气与闪烁的细碎雪晶。
     */
    private static void spawnChargeMist(ClientLevel level, LocalPlayer player, int usedTicks) {
        float progress = Math.max(0.0F, Math.min(1.0F, usedTicks / (float) WeepingFrostItem.CHARGE_TICKS));
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 look = player.getLookAngle();
        // 屏幕右方向始终水平，只随水平朝向变化
        Vec3 right = new Vec3(-Mth.cos(yaw), 0.0D, -Mth.sin(yaw));
        Vec3 up = right.cross(look);
        if (up.lengthSqr() < 1.0E-4D) {
            up = new Vec3(0.0D, 1.0D, 0.0D);
        } else {
            up = up.normalize();
        }
        Vec3 base = WeepingFrostHandRender.mistAnchor(player);
        if (base == null) {
            // 尚未渲染过手持模型时的兜底：沿用旧的屏幕右下近似位置
            base = player.getEyePosition(1.0F).add(look.scale(0.64D)).add(right.scale(0.14D)).add(up.scale(-0.16D));
        }

        // 1) 环绕武器的冰蓝尘雾：沿圆形轨道分布，带切向速度打旋
        float t = player.tickCount * 0.55F;
        int swirl = 6 + (int) (progress * 4.0F + 0.5F);
        float ringRadius = 0.235F - 0.035F * progress;
        for (int i = 0; i < swirl; i++) {
            float ang = t + i * ((float) Math.PI * 2.0F / swirl);
            float rad = ringRadius + 0.035F * Mth.sin(t * 1.3F + i * 1.1F);
            Vec3 pos = base
                .add(right.scale(Mth.cos(ang) * rad))
                .add(up.scale(Mth.sin(ang) * rad))
                .add(look.scale(0.07F * Mth.sin(ang * 2.0F + i * 1.7F)));
            // 切向速度：让雾气绕着武器打旋，并略微朝镜头方向飘散
            double tx = -Mth.sin(ang) * 0.011D;
            double ty = Mth.cos(ang) * 0.011D;
            double tz = 0.006D + Math.random() * 0.006D;
            double vx = right.x * tx + up.x * ty + look.x * tz;
            double vy = right.y * tx + up.y * ty + look.y * tz;
            double vz = right.z * tx + up.z * ty + look.z * tz;
            DustParticleOptions dust = (i % 3 == 0) ? MIST_DEEP : ((i % 3 == 1) ? MIST_BLUE : MIST_PALE);
            level.addParticle(dust,
                pos.x + (Math.random() - 0.5D) * 0.05D,
                pos.y + (Math.random() - 0.5D) * 0.05D,
                pos.z + (Math.random() - 0.5D) * 0.05D,
                vx, vy, vz);
        }
        // 2) 体积白雾：间隔生成，从武器附近缓慢向上飘散
        if ((player.tickCount & 1) == 0) {
            level.addParticle(ParticleTypes.CLOUD,
                base.x + (Math.random() - 0.5D) * 0.24D,
                base.y + (Math.random() - 0.5D) * 0.24D,
                base.z + (Math.random() - 0.5D) * 0.24D,
                -look.x * 0.006D, 0.010D + 0.008D * progress, -look.z * 0.006D);
        }
        // 3) 细碎雪晶：让雾气里有闪烁的冰蓝亮点，靠近蓄满时更密
        if (player.tickCount % (progress > 0.66F ? 2 : 3) == 0) {
            double sp = 0.24D + 0.10D * progress;
            level.addParticle(ParticleTypes.SNOWFLAKE,
                base.x + (Math.random() - 0.5D) * sp,
                base.y + (Math.random() - 0.5D) * sp,
                base.z + (Math.random() - 0.5D) * sp,
                (Math.random() - 0.5D) * 0.012D, 0.014D, (Math.random() - 0.5D) * 0.012D);
        }
    }
}
