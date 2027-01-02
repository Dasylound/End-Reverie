package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonHitboxLayout;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 构造结束时把末影龙各部位判定箱替换为贴合重铸模型的自定义尺寸。 */
@Mixin(EnderDragonPart.class)
public abstract class EnderDragonPartHitboxMixin {

    @Shadow
    @Mutable
    private EntityDimensions size;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void endReverie$applyModelFittedSize(EnderDragon dragon, String name, float width, float height,
                                                 CallbackInfo ci) {
        float[] custom = DragonHitboxLayout.sizeFor(name);
        if (custom == null) return;
        this.size = EntityDimensions.scalable(custom[0], custom[1]);
        ((EnderDragonPart) (Object) this).refreshDimensions();
    }
}
