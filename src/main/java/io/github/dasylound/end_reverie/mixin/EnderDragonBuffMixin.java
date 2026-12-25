package io.github.dasylound.end_reverie.mixin;

import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 强化原版末影龙：
 * - 最大生命 200 -> 400（20 颗心 -> 40 颗心），新生成的龙与旧存档已存在的龙都生效
 * - 撞击伤害 10 -> 20，击退附带的 5 点伤害与龙息保持不变
 * 不写持久化属性修正，卸载模组后末影龙属性自动回到原版，不污染存档。
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonBuffMixin {
    private static final String BUFFED_TAG = "end_reverie_dragon_buffed";
    private static final double MAX_HEALTH = 400.0D;

    @Inject(method = "createAttributes", at = @At("RETURN"))
    private static void endReverie$doubleMaxHealth(CallbackInfoReturnable<AttributeSupplier.Builder> cir) {
        cir.getReturnValue().add(Attributes.MAX_HEALTH, MAX_HEALTH);
    }

    /** 旧存档中已存在的末影龙：读取 NBT 后把当前血量同步补满到新上限，只补一次 */
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void endReverie$buffLoadedDragon(ValueInput input, CallbackInfo ci) {
        EnderDragon self = (EnderDragon) (Object) this;
        if (self.level().isClientSide()) return;
        if (self.getPersistentData().getBooleanOr(BUFFED_TAG, false)) return;
        self.getPersistentData().putBoolean(BUFFED_TAG, true);

        AttributeInstance attr = self.getAttribute(Attributes.MAX_HEALTH);
        double max = attr != null ? attr.getBaseValue() : MAX_HEALTH;
        self.setHealth((float) Math.min(self.getHealth() * 2.0D, max));
    }

    @ModifyConstant(
        method = "hurt(Lnet/minecraft/server/level/ServerLevel;Ljava/util/List;)V",
        constant = @Constant(floatValue = 10.0F)
    )
    private float endReverie$doubleRamDamage(float original) {
        return 20.0F;
    }
}
