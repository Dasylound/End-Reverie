package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;

/**
 * 主手持银特质物品时的蓝白色环绕光晕粒子（类似末地烛的光晕）。
 *
 * 只在客户端 tick 里检测主手：
 * - 主手带活跃银特质 → 在主手物品周围环绕生成蓝白色 DUST 粒子 + 少量 END_ROD 发光粒子；
 * - 主手物品被移走 → 下一 tick 检测不到，立即停止生成（旧粒子自然消散）；
 * - 附魔未结束的物品从背包 / 快捷栏移回主手 → 再次被检测到，粒子重新触发。
 *
 * 每 tick 都实时读取 getMainHandItem()，所以"移出即停、移回即触发"是天然成立的，
 * 无需额外的状态机。
 */
public final class SilverGlintParticles {

    /** 蓝白色（0x9FC8FF），与光效贴图主色一致 */
    private static final DustParticleOptions SILVER_DUST = new DustParticleOptions(0x9FC8FF, 1.0F);

    /** 每隔多少 tick 生成一次蓝白粒子（稀疏） */
    private static final int DUST_INTERVAL = 5;

    /** 环绕半径 */
    private static final double ORBIT_RADIUS = 0.20D;

    /** 环绕角速度（弧度 / tick） */
    private static final double ORBIT_SPEED = 0.22D;

    public static void onClientPostTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) {
            return;
        }

        // 只检测主手：副手持银粉等物品不触发光晕
        ItemStack mainhand = player.getMainHandItem();
        if (!SilverGlintClient.isSilverActive(mainhand)) {
            return;
        }

        // 主手位置：用 yaw 计算稳定的水平右向量（不受俯仰影响，避免视线垂直时向量退化）
        float yaw = player.getYRot() * ((float) Math.PI / 180.0F);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        // 环绕中心：下移到主手握持物品的高度（身体右侧偏前、约在腰胸之间）
        double cx = player.getX() + rightX * 0.45D + forwardX * 0.35D;
        double cy = player.getEyeY() - 0.72D;
        double cz = player.getZ() + rightZ * 0.45D + forwardZ * 0.35D;

        // 每 5 tick 一个蓝白粒子，沿圆周依次出现并带切向速度，形成环绕上升的光晕
        if (player.tickCount % DUST_INTERVAL == 0) {
            double angle = player.tickCount * ORBIT_SPEED;
            double r = ORBIT_RADIUS + (player.getRandom().nextDouble() - 0.5D) * 0.06D;
            double ox = Math.cos(angle) * r;
            double oz = Math.sin(angle) * r;
            // 切向速度营造环绕旋转感，配合轻微上飘
            double vx = -Math.sin(angle) * 0.05D;
            double vz = Math.cos(angle) * 0.05D;
            double vy = 0.04D + player.getRandom().nextDouble() * 0.04D;
            mc.level.addParticle(SILVER_DUST,
                cx + ox,
                cy + (player.getRandom().nextDouble() - 0.5D) * 0.14D,
                cz + oz,
                vx, vy, vz);
        }

        // 少量末地烛粒子增强发光光晕（每 20 tick 一个）
        if (player.tickCount % 20 == 0) {
            double angle = player.tickCount * ORBIT_SPEED;
            mc.level.addParticle(ParticleTypes.END_ROD,
                cx + Math.cos(angle) * ORBIT_RADIUS,
                cy,
                cz + Math.sin(angle) * ORBIT_RADIUS,
                0.0D, 0.04D, 0.0D);
        }
    }

    private SilverGlintParticles() {}
}
