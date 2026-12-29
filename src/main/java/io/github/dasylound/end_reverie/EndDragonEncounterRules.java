package io.github.dasylound.end_reverie;

import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * 末影龙、末影守卫与末影水晶的联动锁 + 龙息治疗：
 * 1. 未击杀任何守卫时，末影龙血量最低锁在半血（200 / 400）；
 * 2. 击杀 1 只守卫后，末影龙最低锁在 1 血，必须杀光 2 只才能击杀；
 * 3. 末影龙未降到半血时，第二只守卫完全免伤（含同帧双杀防护）；
 * 4. 守卫处于龙息火焰云范围内时，每秒回复 1 点生命；
 * 5. 场上仍有末影水晶时，末影龙最低锁在 1 血，拆完所有水晶才能击杀；
 * 6. 第一只末影守卫死亡时，复原被击破的末影水晶并按黑曜石柱坐标补满全部 10 颗（仅一次）。
 */
public final class EndDragonEncounterRules {

    private static final String KILLED_TAG = "end_reverie_guardians_killed";
    private static final String DOOMED_TAG = "end_reverie_guardian_doomed";
    private static final String BROKEN_CRYSTALS_TAG = "end_reverie_broken_crystals";
    private static final AABB END_AREA = new AABB(-512.0D, -128.0D, -512.0D, 512.0D, 384.0D, 512.0D);
    private static final float HEAL_PER_SECOND = 1.0F;
    private static final int HEAL_INTERVAL_TICKS = 20;
    private static long lastHintMillis;

    private EndDragonEncounterRules() {}

    public static void onDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        Level level = target.level();
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;

        if (target instanceof EnderDragon dragon) {
            applyDragonHealthLock(event, dragon, serverLevel);
        } else if (target instanceof EnderGuardianEntity guardian) {
            applyGuardianLock(event, guardian, serverLevel);
        }
    }

    /** 龙血下限：0 杀 -> 半血；1 杀 -> 1 血；2 杀 -> 看水晶；仍有水晶 -> 最低 1 血 */
    private static void applyDragonHealthLock(LivingDamageEvent event, EnderDragon dragon, ServerLevel level) {
        int killed = dragon.getPersistentData().getIntOr(KILLED_TAG, 0);
        float floor;
        if (killed <= 0) {
            floor = dragon.getMaxHealth() * 0.5F;
        } else if (killed == 1) {
            floor = 1.0F;
        } else {
            floor = 0.0F;
        }
        if (hasLivingCrystals(level)) {
            floor = Math.max(floor, 1.0F);
        }
        if (floor <= 0.0F) return;

        float allowed = dragon.getHealth() - floor;
        if (allowed <= 0.0F) {
            event.setAmount(0.0F);
            return;
        }
        if (event.getAmount() > allowed) {
            event.setAmount(allowed);
        }
    }

    /** 龙未半血时只允许击杀第一只守卫；第二只（含同帧双杀）完全免伤 */
    private static void applyGuardianLock(LivingDamageEvent event, EnderGuardianEntity guardian, ServerLevel level) {
        EnderDragon dragon = findDragon(level);
        if (dragon == null) return;
        if (dragon.getHealth() <= dragon.getMaxHealth() * 0.5F) return;

        int killed = dragon.getPersistentData().getIntOr(KILLED_TAG, 0);
        int doomed = 0;
        for (EnderGuardianEntity other : livingGuardians(level)) {
            if (other.getPersistentData().getBooleanOr(DOOMED_TAG, false)) doomed++;
        }
        if (killed + doomed >= 1) {
            event.setAmount(0.0F);
            hint(event.getSource().getEntity());
            return;
        }

        // 第一只守卫受到致命伤害时先打「必死」标记，防止同 tick 内第二只也被秒杀
        if (event.getAmount() >= guardian.getHealth()) {
            guardian.getPersistentData().putBoolean(DOOMED_TAG, true);
        }
    }

    /** 守卫死亡时给末影龙记一次击杀；第一只死亡时复原所有被击破的末影水晶 */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof EnderGuardianEntity)) return;
        Level level = event.getEntity().level();
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;
        EnderDragon dragon = findDragon(serverLevel);
        if (dragon == null) return;
        int killed = dragon.getPersistentData().getIntOr(KILLED_TAG, 0);
        if (killed == 0) {
            restoreBrokenCrystals(serverLevel, dragon);
            refreshAllCrystals(serverLevel);
        }
        dragon.getPersistentData().putInt(KILLED_TAG, killed + 1);
    }

    /** 由 EndDragonFightCrystalTrackerMixin 调用，记录被击破水晶的精确坐标 */
    public static void recordBrokenCrystal(ServerLevel level, EndCrystal crystal) {
        EnderDragon dragon = findDragon(level);
        if (dragon == null) return;
        String raw = dragon.getPersistentData().getStringOr(BROKEN_CRYSTALS_TAG, "");
        String entry = String.format(Locale.ROOT, "%.3f,%.3f,%.3f",
            crystal.getX(), crystal.getY(), crystal.getZ());
        if (!raw.isEmpty()) raw += ";";
        raw += entry;
        dragon.getPersistentData().putString(BROKEN_CRYSTALS_TAG, raw);
    }

    /** 第一只守卫死亡时，把记录中所有被击破的末影水晶一次性复原 */
    private static void restoreBrokenCrystals(ServerLevel level, EnderDragon dragon) {
        String raw = dragon.getPersistentData().getStringOr(BROKEN_CRYSTALS_TAG, "");
        if (raw.isEmpty()) return;
        for (String entry : raw.split(";")) {
            String[] parts = entry.split(",");
            if (parts.length != 3) continue;
            try {
                double x = Double.parseDouble(parts[0]);
                double y = Double.parseDouble(parts[1]);
                double z = Double.parseDouble(parts[2]);
                boolean exists = false;
                AABB near = new AABB(x - 1.0D, y - 1.0D, z - 1.0D, x + 1.0D, y + 1.0D, z + 1.0D);
                for (EndCrystal other : level.getEntitiesOfClass(EndCrystal.class, near)) {
                    if (!other.isRemoved()) { exists = true; break; }
                }
                if (exists) continue;
                EndCrystal restored = new EndCrystal(level, x, y, z);
                level.addFreshEntity(restored);
            } catch (NumberFormatException ignored) {
                // 忽略损坏的坐标条目
            }
        }
        dragon.getPersistentData().remove(BROKEN_CRYSTALS_TAG);
    }

    /** 第一只守卫死亡时，按原版黑曜石柱坐标无条件补满全部末影水晶（不依赖事先记录）。 */
    private static void refreshAllCrystals(ServerLevel level) {
        List<SpikeFeature.EndSpike> spikes = SpikeFeature.getSpikesForLevel(level);
        int spawned = 0;
        for (SpikeFeature.EndSpike spike : spikes) {
            double x = spike.getCenterX() + 0.5D;
            double y = spike.getHeight() + 1.0D;
            double z = spike.getCenterZ() + 0.5D;
            AABB near = new AABB(x - 1.0D, y - 1.0D, z - 1.0D, x + 1.0D, y + 1.0D, z + 1.0D);
            boolean exists = false;
            for (EndCrystal other : level.getEntitiesOfClass(EndCrystal.class, near)) {
                if (other.isAlive() && !other.isRemoved()) {
                    exists = true;
                    break;
                }
            }
            if (exists) continue;
            EndCrystal crystal = new EndCrystal(level, x, y, z);
            level.addFreshEntity(crystal);
            spawned++;
        }
        EndReverie.logInfo("[Dragon] first guardian died: refreshed end crystals, spawned="
            + spawned + ", spikes=" + spikes.size());
    }

    private static boolean hasLivingCrystals(ServerLevel level) {
        for (EndCrystal crystal : level.getEntitiesOfClass(EndCrystal.class, END_AREA)) {
            if (crystal.isAlive() && !crystal.isRemoved()) return true;
        }
        return false;
    }

    /** 每 20 tick 检查是否处于龙息火焰云内，是则回复 1 点生命 */
    public static void onGuardianTick(EnderGuardianEntity guardian) {
        Level level = guardian.level();
        if (level.isClientSide() || !guardian.isAlive()) return;
        if (guardian.tickCount % HEAL_INTERVAL_TICKS != 0) return;
        if (isInsideDragonBreath(guardian)) {
            guardian.heal(HEAL_PER_SECOND);
        }
    }

    private static boolean isInsideDragonBreath(EnderGuardianEntity guardian) {
        ServerLevel level = (ServerLevel) guardian.level();
        AABB box = guardian.getBoundingBox().inflate(16.0D);
        for (AreaEffectCloud cloud : level.getEntitiesOfClass(AreaEffectCloud.class, box)) {
            if (!(cloud.getParticle() instanceof PowerParticleOption option)
                || option.getType() != ParticleTypes.DRAGON_BREATH) continue;
            float radius = cloud.getRadius();
            double dx = guardian.getX() - cloud.getX();
            double dz = guardian.getZ() - cloud.getZ();
            if (dx * dx + dz * dz <= (double) radius * radius
                && Math.abs(guardian.getY() - cloud.getY()) <= (double) radius + 2.0D) {
                return true;
            }
        }
        return false;
    }

    private static EnderDragon findDragon(ServerLevel level) {
        for (EnderDragon dragon : level.getEntitiesOfClass(EnderDragon.class, END_AREA)) {
            if (dragon.isAlive()) return dragon;
        }
        return null;
    }

    private static List<EnderGuardianEntity> livingGuardians(ServerLevel level) {
        List<EnderGuardianEntity> all = level.getEntitiesOfClass(EnderGuardianEntity.class, END_AREA);
        all.removeIf(g -> !g.isAlive());
        return all;
    }

    private static void hint(Entity attacker) {
        if (!(attacker instanceof Player player)) return;
        long now = System.currentTimeMillis();
        if (now - lastHintMillis < 2500L) return;
        lastHintMillis = now;
        player.displayClientMessage(
            Component.literal("需先击杀第一只末影守卫并将末影龙打到半血，才能击杀这只守卫"), true);
    }
}
