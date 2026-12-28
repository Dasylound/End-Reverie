package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.HeartIcePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.IcebergFeature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 原版冰山特征（冻洋里的浮冰/蓝冰山）：冰山真正的冰块都由 {@code setIcebergBlock} 经
 * {@code Feature.setBlock} 写入，这里记录命中的冰块坐标，冰山雕刻/平滑全部完成后在
 * {@code place} 返回前统一替换成「含冰原之心的冰」。
 */
@Mixin(IcebergFeature.class)
public abstract class IcebergFeatureMixin {

    @Inject(method = "place", at = @At("HEAD"))
    private void endReverie$beginHeartIce(FeaturePlaceContext<BlockStateConfiguration> context,
                                          CallbackInfoReturnable<Boolean> cir) {
        HeartIcePlacement.begin(context.level(), context.origin());
    }

    @Redirect(
        method = "setIcebergBlock",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/feature/IcebergFeature;setBlock(Lnet/minecraft/world/level/LevelWriter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V")
    )
    private void endReverie$trackHeartIce(IcebergFeature self, LevelWriter level, BlockPos pos, BlockState state) {
        HeartIcePlacement.record(level, pos, state);
        // 与原版 Feature.setBlock 完全一致：flags = 3
        level.setBlock(pos, state, 3);
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void endReverie$finishHeartIce(FeaturePlaceContext<BlockStateConfiguration> context,
                                           CallbackInfoReturnable<Boolean> cir) {
        HeartIcePlacement.finish(context.level());
    }
}
