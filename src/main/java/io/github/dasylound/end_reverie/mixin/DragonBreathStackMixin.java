package io.github.dasylound.end_reverie.mixin;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让原版龙息瓶（minecraft:dragon_breath）可堆叠，上限 32 个。
 * 1.21.11 的堆叠上限由物品默认数据组件 minecraft:max_stack_size 决定，
 * 原版在 COMMON_ITEM_COMPONENTS 中给所有物品预设为 1。
 * 这里只给龙息瓶的组件表追加 MAX_STACK_SIZE=32，
 * 使背包、物品栏、漏斗、熔炉燃料槽、合成与网络同步天然一致。
 */
@Mixin(Item.class)
public abstract class DragonBreathStackMixin {

    @Shadow private DataComponentMap components;

    private DataComponentMap endReverie$dragonBreathComponents;

    @Inject(method = "components", at = @At("HEAD"), cancellable = true)
    private void endReverie$stackDragonBreath(CallbackInfoReturnable<DataComponentMap> cir) {
        if ((Object) this == Items.DRAGON_BREATH) {
            if (this.endReverie$dragonBreathComponents == null) {
                this.endReverie$dragonBreathComponents = DataComponentMap.composite(
                    this.components,
                    DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 32).build());
            }
            cir.setReturnValue(this.endReverie$dragonBreathComponents);
        }
    }

    @Inject(method = "getDefaultMaxStackSize", at = @At("HEAD"), cancellable = true)
    private void endReverie$defaultStack32(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this == Items.DRAGON_BREATH) {
            cir.setReturnValue(32);
        }
    }
}
