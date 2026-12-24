package io.github.dasylound.end_reverie.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dasylound.end_reverie.MojunFlightVisual;
import io.github.dasylound.end_reverie.MojunItem;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 御剑飞行期间从渲染层摘掉手持墨均（第一人称与第三人称统一经 ItemInHandRenderer.renderItem）。
 * 不改动 ItemStack 组件，因此背包/物品栏里的墨均图标始终正常显示。
 * 脚下飞剑走 ItemStackRenderState 直接提交，不受此注入影响。
 */
@Mixin(ItemInHandRenderer.class)
public abstract class MojunFlightHandMixin {
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void endReverie$hideHeldSwordWhileRiding(
            LivingEntity entity, ItemStack stack, ItemDisplayContext displayContext,
            PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int packedLight,
            CallbackInfo ci) {
        if (entity instanceof Player player
            && stack.getItem() instanceof MojunItem
            && MojunFlightVisual.isVisualizing(player)) {
            ci.cancel();
        }
    }
}
