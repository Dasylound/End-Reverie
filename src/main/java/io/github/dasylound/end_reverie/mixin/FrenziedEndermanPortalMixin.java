package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.FrenziedEnderManEntity;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 狂暴末影人瞬移粒子：把原版紫色 PORTAL 粒子换成红色传送光点。
 * 原版末影人不受影响（仅对 FrenziedEnderManEntity 生效）。
 */
@Mixin(EnderMan.class)
public abstract class FrenziedEndermanPortalMixin {

    private static final int RED = 0xE62020;

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V")
    )
    private void endReverie$redTeleportParticles(
        Level level, ParticleOptions particle, double x, double y, double z,
        double vx, double vy, double vz) {
        if ((Object) this instanceof FrenziedEnderManEntity && particle == ParticleTypes.PORTAL) {
            level.addParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, RED),
                x, y, z, vx, vy, vz);
        } else {
            level.addParticle(particle, x, y, z, vx, vy, vz);
        }
    }
}
