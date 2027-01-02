package io.github.dasylound.end_reverie.accessor;

import net.minecraft.core.BlockPos;

/**
 * 读取/中断服务端玩家的挖掘状态（龙威「打断挖掘」用）。
 * 由 mixin 包内的 {@code ServerPlayerGameModeMixin} 以 @Shadow 实现。
 */
public interface ServerPlayerGameModeAccessor {

    boolean endReverie$isDestroyingBlock();

    void endReverie$setDestroyingBlock(boolean value);

    BlockPos endReverie$getDestroyPos();

    void endReverie$setHasDelayedDestroy(boolean value);
}
