package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.WeepingFrostHandRender;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称手持渲染入口：在 {@code ItemInHandRenderer.renderItem} 前后打标记，
 * 告诉 {@link WeepingFrostHandRender} 当前正在渲染的是否为本地玩家第一人称手持的
 * 「恸哭吧，霜天中的小世界。」。
 */
@Mixin(ItemInHandRenderer.class)
public abstract class WeepingFrostHandMixin {
    @Inject(method = "renderItem", at = @At("HEAD"))
    private void endReverie$beginWeepingFrostOverlay(LivingEntity entity, ItemStack stack,
                                                     ItemDisplayContext context, PoseStack poseStack,
                                                     SubmitNodeCollector collector, int light, CallbackInfo ci) {
        WeepingFrostHandRender.begin(stack, context, entity);
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void endReverie$endWeepingFrostOverlay(LivingEntity entity, ItemStack stack,
                                                   ItemDisplayContext context, PoseStack poseStack,
                                                   SubmitNodeCollector collector, int light, CallbackInfo ci) {
        WeepingFrostHandRender.end();
    }
}
