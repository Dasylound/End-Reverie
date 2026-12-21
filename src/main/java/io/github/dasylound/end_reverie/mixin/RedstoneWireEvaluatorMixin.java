package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.RedstoneBlockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 红石阻断器拦截点之二：红石粉（红石线）之间的功率传递。
 *
 * 原版红石线的 POWER 由 RedstoneWireEvaluator 计算，红石线之间传信号走的是
 * getIncomingWireSignal（直接读相邻线的 POWER 属性），完全绕过
 * BlockStateBase.getSignal，所以只拦后者对红石粉链路无效。
 *
 * DefaultRedstoneWireEvaluator 与 ExperimentalRedstoneWireEvaluator 都继承
 * 这两个基类方法，因此在基类拦截即可同时覆盖两种求值器。
 *
 * 判定用「当前正在计算功率的红石线位置」：落在阻断区内则把它收到的功率归零，
 * 于是该格红石线 POWER=0，信号无法穿过阻断区，回路断开。
 */
@Mixin(RedstoneWireEvaluator.class)
public abstract class RedstoneWireEvaluatorMixin {

    // 一次性诊断：确认本 mixin 的注入是否真的在运行（重启后看日志）。
    private static boolean endReverie$logged = false;

    private static void endReverie$diag() {
        if (!endReverie$logged) {
            endReverie$logged = true;
            System.out.println("[end_reverie] RedstoneWireEvaluatorMixin ACTIVE");
        }
    }

    /** 红石线从相邻红石线收到的功率：范围内归零 */
    @Inject(method = "getIncomingWireSignal", at = @At("RETURN"), cancellable = true)
    private void endReverie$blockWirePower(Level level, BlockPos pos,
                                           CallbackInfoReturnable<Integer> cir) {
        endReverie$diag();
        if (RedstoneBlockerUtil.inRange(level, pos)) {
            cir.setReturnValue(0);
        }
    }

    /** 红石线从相邻信号源（红石火把等）收到的功率：范围内归零 */
    @Inject(method = "getBlockSignal", at = @At("HEAD"), cancellable = true)
    private void endReverie$blockWireSource(Level level, BlockPos pos,
                                            CallbackInfoReturnable<Integer> cir) {
        if (RedstoneBlockerUtil.inRange(level, pos)) {
            cir.setReturnValue(0);
        }
    }
}
