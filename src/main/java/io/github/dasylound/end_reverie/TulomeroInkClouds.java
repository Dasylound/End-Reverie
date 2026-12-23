package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;

/**
 * 墨汁云持续堆积：云存在期间不断喷出放大的墨鱼墨汁粒子，
 * 并对云内玩家补充失明，形成遮蔽视线的墨幕（参考龙息）。
 */
public final class TulomeroInkClouds {

    private TulomeroInkClouds() {}

    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        ServerLevel level = event.server().overworld();
        if (level.getGameTime() % 4 != 0L) return;
        for (AreaEffectCloud cloud : level.getEntitiesOfClass(AreaEffectCloud.class,
                new net.minecraft.world.phys.AABB(-3.0E7D, level.getMinY(), -3.0E7D,
                    3.0E7D, level.getMaxY(), 3.0E7D))) {
            if (!cloud.getTags().contains(TulomeroInkEntity.INK_CLOUD_TAG)) continue;
            double r = cloud.getRadius();
            TulomeroInkEntity.spawnInkPlume(level, cloud.getX(), cloud.getY(), cloud.getZ(), r, 12);
            for (Player player : level.getEntitiesOfClass(Player.class,
                    new net.minecraft.world.phys.AABB(cloud.getX() - r, cloud.getY() - r, cloud.getZ() - r,
                        cloud.getX() + r, cloud.getY() + r, cloud.getZ() + r))) {
                // 云内墨汁糊住双眼：持续遮蔽视线
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 12, 0, true, false));
            }
        }
    }
}
