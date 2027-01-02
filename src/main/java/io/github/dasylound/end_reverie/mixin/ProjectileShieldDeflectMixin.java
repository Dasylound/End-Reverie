package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndDragonEncounterRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 锁血护盾状态下，命中末影龙（各部位）或末影守卫的弹射物被直接弹飞 */
@Mixin(Projectile.class)
public abstract class ProjectileShieldDeflectMixin {

    @Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"), cancellable = true)
    private void endReverie$shieldDeflect(HitResult hitResult,
                                          CallbackInfoReturnable<ProjectileDeflection> cir) {
        if (!(hitResult instanceof EntityHitResult entityHit)) return;
        Entity target = entityHit.getEntity();
        Projectile self = (Projectile) (Object) this;
        if (EndDragonEncounterRules.bounceFromShield(target, self)) {
            cir.setReturnValue(ProjectileDeflection.REVERSE);
        }
    }
}
