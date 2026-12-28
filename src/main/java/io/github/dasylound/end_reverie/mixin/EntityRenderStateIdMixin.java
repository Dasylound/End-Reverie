package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EntityRenderStateIdAccess;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 给 {@link EntityRenderState} 附加实体 id，使 {@code ItemInHandLayer} 能知道当前渲染的是哪位玩家。 */
@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateIdMixin implements EntityRenderStateIdAccess {
    @Unique
    private int endReverie$entityId = -1;

    @Override
    public int endReverie$getEntityId() {
        return this.endReverie$entityId;
    }

    @Override
    public void endReverie$setEntityId(int entityId) {
        this.endReverie$entityId = entityId;
    }
}
