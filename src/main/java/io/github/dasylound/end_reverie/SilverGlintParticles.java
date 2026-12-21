package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;

/**
 * 主手持银特质物品时的蓝白色光晕粒子（类似末地烛的光晕）。
 *
 * 只在客户端 tick 里检测主手：
 * - 主手带活跃银特质 → 在主手处持续生成蓝白色 DUST 粒子 + 少量 END_ROD 发光粒子；
 * - 主手物品被移走 → 下一 tick 检测不到，立即停止生成（旧粒子自然消散）；
 * - 附魔未结束的物品从背包 / 快捷栏移回主手 → 再次被检测到，粒子重新触发。
 *
 * 每 tick 都实时读取 getMainHandItem()，所以"移出即停、移回即触发"是天然成立的，
 * 无需额外的状态机。
 */
public final class SilverGlintParticles {

    /** 蓝白色（0x9FC8FF），与光效贴图主色一致 */
    private static final DustParticleOptions SILVER_DUST = new DustParticleOptions(0x9FC8FF, 1.0F);

    /** 每 tick 生成的粒子数量 */
    private static final int DUST_PER_TICK = 2;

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

        // 主手在身体右侧偏前、略低于眼睛的位置
        double px = player.getX() + rightX * 0.45D + forwardX * 0.40D;
        double py = player.getEyeY() - 0.40D;
        double pz = player.getZ() + rightZ * 0.45D + forwardZ * 0.40D;

        // 蓝白色尘埃粒子：从主手处缓慢上飘 + 轻微横向扩散
        for (int i = 0; i < DUST_PER_TICK; i++) {
            double dx = (player.getRandom().nextDouble() - 0.5D) * 0.12D;
            double dy = 0.10D + player.getRandom().nextDouble() * 0.12D;
            double dz = (player.getRandom().nextDouble() - 0.5D) * 0.12D;
            mc.level.addParticle(SILVER_DUST,
                px + (player.getRandom().nextDouble() - 0.5D) * 0.18D,
                py + (player.getRandom().nextDouble() - 0.5D) * 0.18D,
                pz + (player.getRandom().nextDouble() - 0.5D) * 0.18D,
                dx, dy, dz);
        }

        // 少量末地烛粒子增强发光光晕（每 4 tick 一个）
        if (player.tickCount % 4 == 0) {
            mc.level.addParticle(ParticleTypes.END_ROD,
                px, py, pz,
                0.0D, 0.06D, 0.0D);
        }
    }

    private SilverGlintParticles() {}
}
