package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndermanServantEntity;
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
 * 末影人紫色 PORTAL 粒子替换：
 * - 狂暴末影人 / 末影狂暴仆从 → 红色传送光点
 * - 末影仆从 → 蓝色传送光点
 * 原版末影人不受影响。
 */
@Mixin(EnderMan.class)
public abstract class FrenziedEndermanPortalMixin {

    private static final int RED = 0xE62020;
    private static final int BLUE = 0x2E9BFF;

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V")
    )
    private void endReverie$redTeleportParticles(
        Level level, ParticleOptions particle, double x, double y, double z,
        double vx, double vy, double vz) {
        if (particle == ParticleTypes.PORTAL) {
            if ((Object) this instanceof EndermanServantEntity servant) {
                level.addParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, servant.getAuraColor()),
                    x, y, z, vx, vy, vz);
                return;
            }
            if ((Object) this instanceof FrenziedEnderManEntity) {
                level.addParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, RED),
                    x, y, z, vx, vy, vz);
                return;
            }
        }
        level.addParticle(particle, x, y, z, vx, vy, vz);
    }
}
