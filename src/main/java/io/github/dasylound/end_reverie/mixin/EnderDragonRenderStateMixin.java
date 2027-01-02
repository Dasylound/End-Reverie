package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonRenderStateShield;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 末影龙渲染状态附加一个护盾标记，供自定义护盾层读取。 */
@Mixin(EnderDragonRenderState.class)
public abstract class EnderDragonRenderStateMixin implements DragonRenderStateShield {

    @Unique
    private boolean endReverie$shielded;

    @Override
    public void endReverie$setShielded(boolean shielded) {
        this.endReverie$shielded = shielded;
    }

    @Override
    public boolean endReverie$isShielded() {
        return this.endReverie$shielded;
    }
}
