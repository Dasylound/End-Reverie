package io.github.dasylound.end_reverie.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读取/中断服务端玩家的挖掘状态（龙威「打断挖掘」用）。 */
@Mixin(ServerPlayerGameMode.class)
public interface ServerPlayerGameModeAccessor {

    @Accessor("isDestroyingBlock")
    boolean endReverie$isDestroyingBlock();

    @Accessor("isDestroyingBlock")
    void endReverie$setDestroyingBlock(boolean value);

    @Accessor("destroyPos")
    BlockPos endReverie$getDestroyPos();

    @Accessor("hasDelayedDestroy")
    void endReverie$setHasDelayedDestroy(boolean value);
}
