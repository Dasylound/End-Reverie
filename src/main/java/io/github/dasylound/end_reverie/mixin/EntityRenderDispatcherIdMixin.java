package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EntityRenderStateIdAccess;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 提取实体渲染状态时顺手把实体 id 写入渲染状态。 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherIdMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private <E extends Entity> void endReverie$attachEntityId(E entity, float partialTick,
                                                             CallbackInfoReturnable<EntityRenderState> cir) {
        EntityRenderState state = cir.getReturnValue();
        if (state instanceof EntityRenderStateIdAccess access) {
            access.endReverie$setEntityId(entity.getId());
        }
    }
}
