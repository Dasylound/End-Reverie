package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonHitboxLayout;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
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

    /** 撞墙判定仍按原版尺寸（只用放大的命中判定箱，不让大箱子把龙卡在柱子旁） */
    @ModifyVariable(method = "checkWalls", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private AABB endReverie$shrinkWallCheckBox(AABB box) {
        return DragonHitboxLayout.wallCheckBox(box);
    }
}
