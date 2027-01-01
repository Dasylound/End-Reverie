package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.item.ExecutorSwordItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让「可叠加的耐久物品」在本模组里成立（1.21.11 原版不允许）。
 * <p>
 * 原版 {@code ItemStack.isDamageableItem()} 要求原型自带 DAMAGE 组件，而物品构造校验又禁止
 * 「有 DAMAGE 组件且 MAX_STACK_SIZE &gt; 1」，所以 {@link ExecutorSwordItem} 只写 MAX_DAMAGE
 * 不写 DAMAGE。这里把「代行者之剑 + 有 MAX_DAMAGE + 未设为 UNBREAKABLE」视为可损坏物品，
 * 使原版耐久流程（hurtAndBreak、耐久条、附魔耐久、铁砧修复、损坏破碎）照常工作；
 * 同时放开受损后的堆叠限制（同损伤值的剑仍可叠成一组）。
 */
@Mixin(ItemStack.class)
public abstract class ExecutorSwordDurabilityMixin {

    @Inject(method = "isDamageableItem", at = @At("HEAD"), cancellable = true)
    private void endReverie$executorSwordDamageable(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.getItem() instanceof ExecutorSwordItem
                && self.has(DataComponents.MAX_DAMAGE)
                && !self.has(DataComponents.UNBREAKABLE)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isStackable", at = @At("HEAD"), cancellable = true)
    private void endReverie$executorSwordStackable(CallbackInfoReturnable<Boolean> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.getItem() instanceof ExecutorSwordItem) {
            cir.setReturnValue(self.getMaxStackSize() > 1);
        }
    }
}
