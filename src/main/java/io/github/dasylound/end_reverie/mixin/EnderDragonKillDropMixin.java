package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 原版 EnderDragon.kill(ServerLevel) 直接 remove 实体并通知 EndDragonFight，
 * 不经过 LivingEntity.die() / dropAllDeathLoot()，所以 LivingDropsEvent 对末影龙永不触发。
 * 这里在 kill 头部直接放出必掉战利品：龙骨 1、扭曲龙心 1、影化狂鳞 2。
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonKillDropMixin {
    private static final String DROPPED_TAG = "end_reverie_dragon_drops_spawned";

    @Inject(method = "kill", at = @At("HEAD"))
    private void endReverie$spawnDragonDrops(ServerLevel level, CallbackInfo ci) {
        EnderDragon self = (EnderDragon) (Object) this;
        if (self.getPersistentData().getBooleanOr(DROPPED_TAG, false)) return;
        self.getPersistentData().putBoolean(DROPPED_TAG, true);

        double x = self.getX();
        double y = self.getY();
        double z = self.getZ();
        level.addFreshEntity(new ItemEntity(level, x, y, z,
            new ItemStack(EndReverie.DRAGON_BONE.get(), 1)));
        level.addFreshEntity(new ItemEntity(level, x, y, z,
            new ItemStack(EndReverie.TWISTED_DRAGON_HEART.get(), 1)));
        level.addFreshEntity(new ItemEntity(level, x, y, z,
            new ItemStack(EndReverie.SHADOW_FRENZY_SCALE.get(), 2)));
        EndReverie.logInfo("[Dragon] kill drops: dragon_bone x1, twisted_dragon_heart x1, shadow_frenzy_scale x2");
    }
}
