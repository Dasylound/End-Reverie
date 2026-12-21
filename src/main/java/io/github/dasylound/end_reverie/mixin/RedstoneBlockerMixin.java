package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 红石阻断器核心：拦截所有方块信号的读取，若信号源位置落在任一阻断器的
 * 5×5×5（各轴 ±2 格）范围内，就把信号强度强制归零，令红石回路无法闭合。
 *
 * 注入点 BlockStateBase.getSignal / getDirectSignal 是所有红石元件读信号的
 * 统一包装器（SignalGetter 接口最终都调用到这里），pos 即信号源方块位置。
 * 反查 pos 周围 ±2 格是否有阻断器，避免维护全局注册表。
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class RedstoneBlockerMixin {

    private static boolean endReverie$inRange(BlockGetter level, BlockPos pos) {
        var blocker = EndReverie.REDSTONE_BLOCKER.get();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (level.getBlockState(cursor).is(blocker)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // pos 是信号源，pos.relative(dir) 是接收方；任一端落在阻断范围内即归零，确保范围内回路彻底断开。
    private static boolean endReverie$blocked(BlockGetter level, BlockPos pos, Direction direction) {
        if (endReverie$inRange(level, pos)) return true;
        return direction != null && endReverie$inRange(level, pos.relative(direction));
    }

    @Inject(method = "getSignal(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)I",
            at = @At("HEAD"), cancellable = true)
    private void endReverie$blockSignal(BlockGetter level, BlockPos pos, Direction direction,
                                        CallbackInfoReturnable<Integer> cir) {
        if (endReverie$blocked(level, pos, direction)) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "getDirectSignal(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)I",
            at = @At("HEAD"), cancellable = true)
    private void endReverie$blockDirectSignal(BlockGetter level, BlockPos pos, Direction direction,
                                              CallbackInfoReturnable<Integer> cir) {
        if (endReverie$blocked(level, pos, direction)) {
            cir.setReturnValue(0);
        }
    }
}
