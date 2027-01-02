package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.accessor.ServerPlayerGameModeAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 暴露服务端玩家挖掘状态（龙威「打断挖掘」用）：
 * 实现 {@link ServerPlayerGameModeAccessor}，字段走 @Shadow。
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin implements ServerPlayerGameModeAccessor {

    @Shadow private boolean isDestroyingBlock;
    @Shadow private BlockPos destroyPos;
    @Shadow private boolean hasDelayedDestroy;

    @Override
    public boolean endReverie$isDestroyingBlock() {
        return this.isDestroyingBlock;
    }

    @Override
    public void endReverie$setDestroyingBlock(boolean value) {
        this.isDestroyingBlock = value;
    }

    @Override
    public BlockPos endReverie$getDestroyPos() {
        return this.destroyPos;
    }

    @Override
    public void endReverie$setHasDelayedDestroy(boolean value) {
        this.hasDelayedDestroy = value;
    }
}
