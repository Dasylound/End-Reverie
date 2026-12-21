package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/**
 * 手持银特质物品时的蓝白色光晕粒子（类似末地烛的光晕）。
 *
 * 在客户端 tick 里检测主手 / 副手物品：
 * - 带活跃银特质 → 在手中位置持续生成蓝白色 DUST 粒子 + 少量 END_ROD 发光粒子；
 * - 粒子从手中缓慢上飘、带轻微扩散，营造发光光晕。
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

        // 主手优先，副手也可触发
        ItemStack mainhand = player.getMainHandItem();
        ItemStack offhand = player.getOffhandItem();
        boolean mainSilver = SilverGlintClient.isSilverActive(mainhand);
        boolean offSilver = SilverGlintClient.isSilverActive(offhand);
        if (!mainSilver && !offSilver) {
            return;
        }

        // 手持位置：眼睛前方偏下（第一人称手中的物品大致所在）
        Vec3 look = player.getLookAngle();
        double px = player.getX() + look.x * 0.55D;
        double py = player.getEyeY() - 0.35D;
        double pz = player.getZ() + look.z * 0.55D;

        // 蓝白色尘埃粒子：缓慢上飘 + 轻微横向扩散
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
