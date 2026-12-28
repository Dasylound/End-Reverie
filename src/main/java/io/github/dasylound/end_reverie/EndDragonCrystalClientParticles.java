package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;

/** 手持终焉龙晶时的紫黑末影龙息环绕粒子（纯客户端表现）。 */
public final class EndDragonCrystalClientParticles {
    private EndDragonCrystalClientParticles() {}

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) return;
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (!main.is(EndReverie.END_DRAGON_CRYSTAL.get())
            && !off.is(EndReverie.END_DRAGON_CRYSTAL.get())
            && !main.is(EndReverie.FORMATTED_END_DRAGON_CRYSTAL.get())
            && !off.is(EndReverie.FORMATTED_END_DRAGON_CRYSTAL.get())) return;
        if (player.tickCount % 2 != 0) return;

        double baseAngle = player.tickCount * 0.22D;
        for (int i = 0; i < 3; i++) {
            double a = baseAngle + i * (Math.PI * 2.0D / 3.0D);
            double x = player.getX() + Math.cos(a) * 0.45D;
            double z = player.getZ() + Math.sin(a) * 0.45D;
            double y = player.getY() + 0.85D + Math.sin(player.tickCount * 0.11D + i) * 0.28D;
            mc.level.addParticle(i == 0 ? ParticleTypes.END_ROD : ParticleTypes.PORTAL,
                x, y, z, 0.0D, 0.02D, 0.0D);
        }
    }
}
