package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonMeshFactory;
import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.monster.dragon.EnderDragonModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 兜底接管 EnderDragonModel.createBodyLayer；主安装在 EnderDragonAppearanceMixin 构造尾部。 */
@Mixin(EnderDragonModel.class)
public abstract class EnderDragonModelRebuildMixin {

    @Inject(method = "createBodyLayer", at = @At("HEAD"), cancellable = true)
    private static void endReverie$rebuildDragonMesh(CallbackInfoReturnable<LayerDefinition> cir) {
        EndReverie.logInfo("[DragonModel] createBodyLayer hook applied");
        cir.setReturnValue(DragonMeshFactory.createLayer());
    }
}
