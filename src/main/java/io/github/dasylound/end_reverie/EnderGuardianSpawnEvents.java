package io.github.dasylound.end_reverie;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * 末影龙出场时，在龙周围补足 2 只末影守卫。
 * 附近已有存活守卫则不重复生成，防止反复进出末地堆怪；
 * 读档加载（loadedFromDisk）不触发，只在真正「出场」时补位。
 * 同时在此注册末影龙 / 末影守卫的联动锁与龙息治疗监听。
 */
public final class EnderGuardianSpawnEvents {

    private static final int GUARDIAN_COUNT = 2;
    private static final double SEARCH_RADIUS = 48.0D;

    static {
        LivingDamageEvent.BUS.addListener(EndDragonEncounterRules::onDamage);
        LivingDeathEvent.BUS.addListener(EndDragonEncounterRules::onDeath);
    }

    private EnderGuardianSpawnEvents() {}

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk()) return;
        Level level = event.getLevel();
        if (level.isClientSide() || level.dimension() != Level.END) return;
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        AABB area = new AABB(
            dragon.getX() - SEARCH_RADIUS, dragon.getY() - SEARCH_RADIUS, dragon.getZ() - SEARCH_RADIUS,
            dragon.getX() + SEARCH_RADIUS, dragon.getY() + SEARCH_RADIUS, dragon.getZ() + SEARCH_RADIUS);
        List<EnderGuardianEntity> existing = serverLevel.getEntitiesOfClass(EnderGuardianEntity.class, area);
        int alive = 0;
        for (EnderGuardianEntity g : existing) {
            if (g.isAlive()) alive++;
        }
        int missing = GUARDIAN_COUNT - alive;
        if (missing <= 0) return;

        for (int i = 0; i < missing; i++) {
            BlockPos pos = findSpawnPos(serverLevel, dragon, i, missing);
            if (pos == null) continue;
            EnderGuardianEntity guardian = EndReverie.END_GUARDIAN.get()
                .spawn(serverLevel, pos, EntitySpawnReason.EVENT);
            if (guardian != null) {
                guardian.setPersistenceRequired();
                EndReverie.logInfo("[Guardian] spawned end guardian at " + guardian.blockPosition()
                    + " (id=" + guardian.getId() + ")");
            }
        }
    }

    /** 在龙周围找一处落脚点：两个方向错开，优先落在末地地面上方 */
    private static BlockPos findSpawnPos(ServerLevel level, EnderDragon dragon, int index, int total) {
        double baseAngle = (index * 2.0D * Math.PI) / Math.max(1, total)
            + level.getRandom().nextDouble() * 0.8D;
        double radius = 6.0D + level.getRandom().nextDouble() * 4.0D;
        int x = Mth.floor(dragon.getX() + Math.cos(baseAngle) * radius);
        int z = Mth.floor(dragon.getZ() + Math.sin(baseAngle) * radius);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1;
        return new BlockPos(x, y, z);
    }
}
