package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonHitboxLayout;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 末影龙各部位碰撞箱随 2 倍渲染模型同步放大并重排位置（替代原版 aiStep 中各 tickPart 的坐标）。 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonHitboxMixin {

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;tickPart(Lnet/minecraft/world/entity/boss/enderdragon/EnderDragonPart;DDD)V")
    )
    private static void endReverie$fitHitboxes(EnderDragon dragon, EnderDragonPart part,
                                               double dx, double dy, double dz) {
        DragonHitboxLayout.place(dragon, part, dx, dy, dz);
    }
}
