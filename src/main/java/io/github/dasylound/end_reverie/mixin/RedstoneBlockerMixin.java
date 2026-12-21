package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.RedstoneBlockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 红石阻断器拦截点之一：方块对外输出的信号（getSignal / getDirectSignal）。
 *
 * 覆盖「信号源直读」场景：红石火把、中继器、活塞、红石灯等直接读相邻方块的
 * 信号时走这里。pos 即信号源方块位置，落在阻断区内则归零。
 *
 * 注意：红石粉（RedStoneWireBlock）之间的功率传递不走这里，而是由
 * RedstoneWireEvaluatorMixin 单独拦截。
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class RedstoneBlockerMixin {

    @Inject(method = "getSignal(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)I",
            at = @At("HEAD"), cancellable = true)
    private void endReverie$blockSignal(BlockGetter level, BlockPos pos, Direction direction,
                                        CallbackInfoReturnable<Integer> cir) {
        if (RedstoneBlockerUtil.inRange(level, pos)) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "getDirectSignal(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)I",
            at = @At("HEAD"), cancellable = true)
    private void endReverie$blockDirectSignal(BlockGetter level, BlockPos pos, Direction direction,
                                              CallbackInfoReturnable<Integer> cir) {
        if (RedstoneBlockerUtil.inRange(level, pos)) {
            cir.setReturnValue(0);
        }
    }
}
