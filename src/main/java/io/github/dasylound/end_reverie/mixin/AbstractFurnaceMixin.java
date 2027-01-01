package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.AbstractFurnaceAccessor;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 高炉方块实体 Mixin：实现 {@link AbstractFurnaceAccessor}，
 * 暴露剩余燃烧时间 {@code litTimeRemaining} 供银质电池抽走燃烧时间充电。
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class AbstractFurnaceMixin implements AbstractFurnaceAccessor {

    @Shadow
    private int litTimeRemaining;

    @Override
    public int endReverie$getLitTimeRemaining() {
        return this.litTimeRemaining;
    }

    @Override
    public void endReverie$setLitTimeRemaining(int value) {
        this.litTimeRemaining = value;
    }
}
