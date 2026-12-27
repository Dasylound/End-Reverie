package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 手持鞣弱水御晶胞或淬炼水枪晶段时，等同携带一枚末影水晶给末影龙回血：
 * 每 10 tick 回 2.0 点（与水晶翻倍后的回血量一致），须在龙周围 32 格内。
 */
@Mixin(EnderDragon.class)
public abstract class EndDragonHeldCrystalHealMixin {

    @Inject(method = "checkCrystals", at = @At("RETURN"))
    private void endReverie$healFromHeldCrystal(CallbackInfo ci) {
        EnderDragon dragon = (EnderDragon) (Object) this;
        if (dragon.tickCount % 10 != 0) return;
        if (!(dragon.level() instanceof ServerLevel level)) return;
        if (dragon.getHealth() >= dragon.getMaxHealth()) return;
        var box = dragon.getBoundingBox().inflate(32.0D);
        for (ServerPlayer player : level.players()) {
            if (!box.contains(player.position())) continue;
            if (isCrystalItem(player.getMainHandItem()) || isCrystalItem(player.getOffhandItem())) {
                dragon.setHealth(Math.min(dragon.getMaxHealth(), dragon.getHealth() + 2.0F));
                return;
            }
        }
    }

    private static boolean isCrystalItem(ItemStack stack) {
        return stack.is(EndReverie.FRAIL_CRYSTAL_GRASP.get())
            || stack.is(EndReverie.TEMPERED_CRYSTAL.get());
    }
}
