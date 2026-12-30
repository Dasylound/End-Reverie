package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.HeartIcePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.BlockPileFeature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.BlockPileConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 原版方块堆特征：雪原村庄装饰里的「冰堆」（{@code minecraft:pile_ice}，由浮冰/蓝冰组成）
 * 也走 {@code BlockPileFeature}。只对冰类方块生效，草堆/南瓜/西瓜/雪堆等其他方块堆不受影响。
 */
@Mixin(BlockPileFeature.class)
public abstract class BlockPileFeatureMixin {

    @Inject(method = "place", at = @At("HEAD"))
    private void endReverie$beginHeartIce(FeaturePlaceContext<BlockPileConfiguration> context,
                                          CallbackInfoReturnable<Boolean> cir) {
        HeartIcePlacement.begin(context.level(), context.origin());
    }

    @Redirect(
        method = "tryPlaceBlock",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z")
    )
    private boolean endReverie$trackHeartIce(LevelAccessor level, BlockPos pos, BlockState state, int flags) {
        HeartIcePlacement.record(level, pos, state);
        return level.setBlock(pos, state, flags);
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void endReverie$finishHeartIce(FeaturePlaceContext<BlockPileConfiguration> context,
                                           CallbackInfoReturnable<Boolean> cir) {
        HeartIcePlacement.finish(context.level());
    }
}
