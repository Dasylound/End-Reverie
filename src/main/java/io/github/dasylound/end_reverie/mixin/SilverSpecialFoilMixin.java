package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.SilverGlintClient;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 让带活跃银特质的物品走 ItemStackRenderState.FoilType.SPECIAL 分支，
 * 从而与普通附魔（STANDARD，紫光）区分开。
 *
 * 拦截 BlockModelWrapper.update 里对 hasSpecialAnimatedTexture(stack) 的调用：
 * - 银特质物品 → true → SPECIAL
 * - 其他物品 → 保持原版逻辑（指南针/时钟为 true，其余 false）
 */
@Mixin(net.minecraft.client.renderer.item.BlockModelWrapper.class)
public abstract class SilverSpecialFoilMixin {

    @Redirect(
        method = "update",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/BlockModelWrapper;hasSpecialAnimatedTexture(Lnet/minecraft/world/item/ItemStack;)Z")
    )
    private boolean endReverie$silverSpecial(ItemStack stack) {
        if (SilverGlintClient.isSilverActive(stack)) {
            return true;
        }
        // 原版逻辑：指南针或时钟
        return stack.is(ItemTags.COMPASSES) || stack.is(Items.CLOCK);
    }
}
