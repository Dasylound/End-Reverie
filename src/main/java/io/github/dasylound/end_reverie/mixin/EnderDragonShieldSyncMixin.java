package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.DragonShieldAccess;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 给原版末影龙加一个同步到客户端的布尔数据：是否处于锁血无敌护盾状态。 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonShieldSyncMixin implements DragonShieldAccess {

    @Unique
    private static final EntityDataAccessor<Boolean> endReverie$SHIELDED =
        SynchedEntityData.defineId(EnderDragon.class, EntityDataSerializers.BOOLEAN);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void endReverie$defineShieldData(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(endReverie$SHIELDED, false);
    }

    @Override
    public void endReverie$setShielded(boolean shielded) {
        EnderDragon self = (EnderDragon) (Object) this;
        if (self.getEntityData().get(endReverie$SHIELDED) != shielded) {
            self.getEntityData().set(endReverie$SHIELDED, shielded);
        }
    }

    @Override
    public boolean endReverie$isShielded() {
        return ((EnderDragon) (Object) this).getEntityData().get(endReverie$SHIELDED);
    }
}
