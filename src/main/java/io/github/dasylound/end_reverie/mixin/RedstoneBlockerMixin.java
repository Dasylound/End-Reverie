package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.RedstoneBlockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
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

    private static final Logger endReverie$LOGGER = LogManager.getLogger("EndReverie-RedstoneMixin");
    private static volatile int endReverie$diagCount = 0;

    static {
        endReverie$LOGGER.info("MIXIN APPLIED: RedstoneBlockerMixin class initialized");
    }

    private static void endReverie$diag(String where, BlockGetter level, BlockPos pos) {
        int n = endReverie$diagCount;
        if (n < 20) {
            endReverie$diagCount = n + 1;
            endReverie$LOGGER.info("CALLED {} at pos={} inRange={}", where, pos,
                    RedstoneBlockerUtil.inRange(level, pos));
        }
    }

    @Inject(method = "getSignal", at = @At("HEAD"), cancellable = true)
    private void endReverie$blockSignal(BlockGetter level, BlockPos pos, Direction direction,
                                        CallbackInfoReturnable<Integer> cir) {
        endReverie$diag("getSignal", level, pos);
        if (RedstoneBlockerUtil.inRange(level, pos)) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "getDirectSignal", at = @At("HEAD"), cancellable = true)
    private void endReverie$blockDirectSignal(BlockGetter level, BlockPos pos, Direction direction,
                                              CallbackInfoReturnable<Integer> cir) {
        endReverie$diag("getDirectSignal", level, pos);
        if (RedstoneBlockerUtil.inRange(level, pos)) {
            cir.setReturnValue(0);
        }
    }
}
