package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraftforge.event.entity.living.MobSpawnEvent;

/**
 * 图洛美罗自然生成管控：每只之间水平间隔不小于 3000 格，且常驻不消失。
 * 仅作用于 NATURAL 自然刷新，刷怪蛋与指令不受限制。
 */
public final class TulomeroPopulation {

    private TulomeroPopulation() {}

    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        var mob = event.getEntity();
        if (!(mob instanceof TulomeroEntity tulomero)) return;
        if (event.getSpawnReason() != EntitySpawnReason.NATURAL) return;
        if (!(mob.level() instanceof ServerLevel level)) return;

        BlockPos pos = mob.blockPosition();
        if (!TulomeroRegistry.hasSpacing(level, pos.getX(), pos.getZ())) {
            event.setSpawnCancelled(true);
            return;
        }
        TulomeroRegistry.get(level).register(pos);
        tulomero.setPersistenceRequired();
        org.apache.logging.log4j.LogManager.getLogger(TulomeroPopulation.class)
            .info("[End-Reverie] 海怪图洛美罗自然生成于 {}（间隔 ≥ {} 格）", pos, TulomeroRegistry.MIN_SPACING);
    }
}
