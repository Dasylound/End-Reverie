package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * 龙炎·终末赭霆裁世 正常挥刀与释放技能不消耗耐久。
 * <p>耐久只由 {@code FinalOchreThunderBladeItem.setCrystals} 在引爆终焉龙晶时主动按半扣除，
 * 因此这里拦下原版所有 {@code hurtAndBreak} 重载，杜绝攻击、格挡或附魔带来的额外磨损。
 */
@Mixin(ItemStack.class)
public abstract class FinalBladeDurabilityMixin {

    private boolean endReverie$isFinalBlade() {
        net.minecraft.world.item.ItemStack self = (net.minecraft.world.item.ItemStack) (Object) this;
        // 格式化裁世之刃为创造武器：同样永不磨损（死亡回归也不消耗耐久）
        return self.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())
            || self.is(EndReverie.FORMATTED_CLEAVE_BLADE.get());
    }

    @Inject(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
        at = @At("HEAD"), cancellable = true)
    private void endReverie$noWearServer(int amount, ServerLevel level, ServerPlayer player,
                                         Consumer<ItemStack> onBreak, CallbackInfo ci) {
        if (endReverie$isFinalBlade()) ci.cancel();
    }

    @Inject(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;)V",
        at = @At("HEAD"), cancellable = true)
    private void endReverie$noWearHand(int amount, LivingEntity entity, InteractionHand hand,
                                       CallbackInfo ci) {
        if (endReverie$isFinalBlade()) ci.cancel();
    }

    @Inject(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V",
        at = @At("HEAD"), cancellable = true)
    private void endReverie$noWearSlot(int amount, LivingEntity entity, EquipmentSlot slot,
                                       CallbackInfo ci) {
        if (endReverie$isFinalBlade()) ci.cancel();
    }
}
