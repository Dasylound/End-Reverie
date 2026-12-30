package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.HeartIcePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.IceSpikeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 原版冰刺特征（冰刺平原里的冰柱/冰锥）：记录每个放置的浮冰方块，放置结束后按 1/1000 概率
 * 把命中的方块替换为「含冰原之心的冰」。只记录、不改写形状算法读取的方块，避免影响冰刺轮廓。
 */
@Mixin(IceSpikeFeature.class)
public abstract class IceSpikeFeatureMixin {

    @Inject(method = "place", at = @At("HEAD"))
    private void endReverie$beginHeartIce(FeaturePlaceContext<NoneFeatureConfiguration> context,
                                          CallbackInfoReturnable<Boolean> cir) {
        HeartIcePlacement.begin(context.level(), context.origin());
    }

    @Redirect(
        method = "place",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/feature/IceSpikeFeature;setBlock(Lnet/minecraft/world/level/LevelWriter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V")
    )
    private void endReverie$trackHeartIce(IceSpikeFeature self, LevelWriter level, BlockPos pos, BlockState state) {
        HeartIcePlacement.record(level, pos, state);
        // 与原版 Feature.setBlock 完全一致：flags = 3
        level.setBlock(pos, state, 3);
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void endReverie$finishHeartIce(FeaturePlaceContext<NoneFeatureConfiguration> context,
                                           CallbackInfoReturnable<Boolean> cir) {
        HeartIcePlacement.finish(context.level());
    }
}
