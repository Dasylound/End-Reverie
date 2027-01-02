package io.github.dasylound.end_reverie;

import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * 末影龙、末影守卫与末影水晶的联动锁 + 龙息治疗：
 * 1. 未击杀任何守卫时，末影龙血量最低锁在半血（200 / 400）；
 * 2. 击杀 1 只守卫后，末影龙最低锁在 1 血，必须杀光 2 只才能击杀；
 * 3. 末影龙未降到半血时，第二只守卫完全免伤（含同帧双杀防护）；
 * 4. 守卫处于龙息火焰云范围内时，每秒回复 1 点生命；
 * 5. 场上仍有末影水晶时，末影龙最低锁在 1 血，拆完所有水晶才能击杀；
 * 6. 第一只末影守卫死亡时，复原被击破的末影水晶并按黑曜石柱坐标补满全部 10 颗（仅一次）；
 * 7. 末影龙 / 守卫处于锁血无敌状态时，外围显示护盾特效并弹飞射来的弹射物；
 * 8. 守卫不会被末影龙自身（龙息、火球、撞击）误伤，掉进虚空会被拉回主岛。
 */
public final class EndDragonEncounterRules {

    private static final String KILLED_TAG = "end_reverie_guardians_killed";
    private static final String DOOMED_TAG = "end_reverie_guardian_doomed";
    private static final String BROKEN_CRYSTALS_TAG = "end_reverie_broken_crystals";
    private static final AABB END_AREA = new AABB(-512.0D, -128.0D, -512.0D, 512.0D, 384.0D, 512.0D);
    private static final float HEAL_PER_SECOND = 1.0F;
    private static final int HEAL_INTERVAL_TICKS = 20;
    /** 守卫掉到该高度以下视为失足坠入虚空，拉回主岛 */
    private static final double GUARDIAN_RESCUE_Y = 20.0D;
    /** 末影龙护盾椭球半径（格，随 2 倍模型，与渲染层一致） */
    public static final double DRAGON_SHIELD_RX = 15.5D;
    public static final double DRAGON_SHIELD_RY = 7.5D;
    public static final double DRAGON_SHIELD_RZ = 16.0D;
    public static final double DRAGON_SHIELD_CENTER_Y = 5.0D;
    /** 守卫护盾椭球半径（格，与渲染层一致） */
    public static final double GUARDIAN_SHIELD_RX = 1.85D;
    public static final double GUARDIAN_SHIELD_RY = 2.95D;
    public static final double GUARDIAN_SHIELD_CENTER_Y = 2.5D;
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
    private static float dragonHealthFloor(EnderDragon dragon, ServerLevel level) {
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
        return floor;
    }

    /** 末影龙是否处于锁血无敌状态（当前血量已到下限） */
    public static boolean isDragonShielded(EnderDragon dragon, ServerLevel level) {
        if (dragon == null || !dragon.isAlive()) return false;
        float floor = dragonHealthFloor(dragon, level);
        return floor > 0.0F && dragon.getHealth() <= floor;
    }

    private static void applyDragonHealthLock(LivingDamageEvent event, EnderDragon dragon, ServerLevel level) {
        float floor = dragonHealthFloor(dragon, level);
        if (floor <= 0.0F) return;

        float allowed = dragon.getHealth() - floor;
        if (allowed <= 0.0F) {
            event.setAmount(0.0F);
            shieldBlockFeedback(level, dragon);
            return;
        }
        if (event.getAmount() > allowed) {
            event.setAmount(allowed);
        }
    }

    /**
     * 守卫是否处于联动锁免伤状态：龙仍高于半血且已有 1 只守卫死亡/处于必死标记。
     * 与 {@link #applyGuardianLock} 使用同一判定，保证护盾显示与实际免伤一致。
     */
    private static boolean isGuardianImmune(EnderGuardianEntity guardian, ServerLevel level) {
        EnderDragon dragon = findDragon(level);
        if (dragon == null) return false;
        if (dragon.getHealth() <= dragon.getMaxHealth() * 0.5F) return false;

        int killed = dragon.getPersistentData().getIntOr(KILLED_TAG, 0);
        int doomed = 0;
        for (EnderGuardianEntity other : livingGuardians(level)) {
            if (other.getPersistentData().getBooleanOr(DOOMED_TAG, false)) doomed++;
        }
        return killed + doomed >= 1;
    }

    /** 末影守卫是否处于锁血无敌状态 */
    public static boolean isGuardianShielded(EnderGuardianEntity guardian, ServerLevel level) {
        return guardian != null && guardian.isAlive() && isGuardianImmune(guardian, level);
    }

    /** 龙自身（含龙息云、火球、撞击）对守卫的伤害一律无效，避免第二只守卫被自己的龙杀死 */
    private static boolean isFromDragon(DamageSource source) {
        Entity src = source.getEntity();
        Entity direct = source.getDirectEntity();
        return src instanceof EnderDragon || direct instanceof EnderDragon
            || src instanceof DragonFireball || direct instanceof DragonFireball
            || src instanceof AreaEffectCloud || direct instanceof AreaEffectCloud;
    }

    /** 龙未半血时只允许击杀第一只守卫；第二只（含同帧双杀）完全免伤 */
    private static void applyGuardianLock(LivingDamageEvent event, EnderGuardianEntity guardian, ServerLevel level) {
        if (isFromDragon(event.getSource())) {
            event.setAmount(0.0F);
            return;
        }
        if (!isGuardianImmune(guardian, level)) {
            // 第一只守卫受到致命伤害时先打「必死」标记，防止同 tick 内第二只也被秒杀
            if (event.getAmount() >= guardian.getHealth()) {
                guardian.getPersistentData().putBoolean(DOOMED_TAG, true);
            }
            return;
        }
        event.setAmount(0.0F);
        hint(event.getSource().getEntity());
        shieldBlockFeedback(level, guardian);
    }

    /** 守卫死亡时给末影龙记一次击杀；第一只死亡时复原所有被击破的末影水晶 */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof EnderGuardianEntity)) return;
        Level level = event.getEntity().level();
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) return;
        EndReverie.logInfo("[Guardian] end guardian died id=" + event.getEntity().getId()
            + " source=" + event.getSource().getMsgId() + " at " + event.getEntity().blockPosition());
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

    // ==================== 锁血护盾：状态同步 + 粒子 + 弹射物弹飞 ====================

    /** 末影龙每 tick 调用：按锁血规则同步护盾状态并生成环境粒子 */
    public static void tickDragonShield(EnderDragon dragon, ServerLevel level) {
        boolean shielded = isDragonShielded(dragon, level);
        DragonShieldAccess access = (DragonShieldAccess) dragon;
        if (access.endReverie$isShielded() != shielded) {
            access.endReverie$setShielded(shielded);
            if (shielded) {
                level.playSound(null, dragon.getX(), dragon.getY() + DRAGON_SHIELD_CENTER_Y, dragon.getZ(),
                    SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 0.9F, 1.3F);
            }
        }
        if (shielded && dragon.tickCount % 2 == 0) {
            for (int i = 0; i < 3; i++) {
                double theta = level.random.nextDouble() * Math.PI * 2.0D;
                double cosPhi = level.random.nextDouble() * 2.0D - 1.0D;
                double sinPhi = Math.sqrt(Math.max(0.0D, 1.0D - cosPhi * cosPhi));
                double px = dragon.getX() + Math.cos(theta) * sinPhi * DRAGON_SHIELD_RX;
                double py = dragon.getY() + DRAGON_SHIELD_CENTER_Y + cosPhi * DRAGON_SHIELD_RY;
                double pz = dragon.getZ() + Math.sin(theta) * sinPhi * DRAGON_SHIELD_RZ;
                level.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    /** 每 20 tick 检查是否处于龙息火焰云内，是则回复 1 点生命；每 tick 维护护盾与坠落救援 */
    public static void onGuardianTick(EnderGuardianEntity guardian) {
        Level level = guardian.level();
        if (level.isClientSide() || !guardian.isAlive()) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        updateGuardianShield(guardian, serverLevel);
        rescueFallenGuardian(guardian, serverLevel);

        if (guardian.tickCount % HEAL_INTERVAL_TICKS == 0 && isInsideDragonBreath(guardian)) {
            guardian.heal(HEAL_PER_SECOND);
        }
    }

    private static void updateGuardianShield(EnderGuardianEntity guardian, ServerLevel level) {
        boolean shielded = isGuardianShielded(guardian, level);
        if (guardian.isShielded() != shielded) {
            guardian.setShielded(shielded);
            if (shielded) {
                level.playSound(null, guardian.getX(), guardian.getY() + GUARDIAN_SHIELD_CENTER_Y, guardian.getZ(),
                    SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 0.8F, 1.4F);
            }
        }
        if (shielded && guardian.tickCount % 2 == 0) {
            for (int i = 0; i < 2; i++) {
                double theta = level.random.nextDouble() * Math.PI * 2.0D;
                double cosPhi = level.random.nextDouble() * 2.0D - 1.0D;
                double sinPhi = Math.sqrt(Math.max(0.0D, 1.0D - cosPhi * cosPhi));
                double px = guardian.getX() + Math.cos(theta) * sinPhi * GUARDIAN_SHIELD_RX;
                double py = guardian.getY() + GUARDIAN_SHIELD_CENTER_Y + cosPhi * GUARDIAN_SHIELD_RY;
                double pz = guardian.getZ() + Math.sin(theta) * sinPhi * GUARDIAN_SHIELD_RX;
                level.sendParticles(ParticleTypes.ENCHANT, px, py, pz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    /** 守卫从主岛边缘掉入虚空时拉回主岛地面，避免“打着打着不见了” */
    private static void rescueFallenGuardian(EnderGuardianEntity guardian, ServerLevel level) {
        if (guardian.getY() >= GUARDIAN_RESCUE_Y) return;
        double anchorX = 0.0D;
        double anchorZ = 0.0D;
        EnderDragon dragon = findDragon(level);
        if (dragon != null && Math.abs(dragon.getX()) < 45.0D && Math.abs(dragon.getZ()) < 45.0D) {
            anchorX = dragon.getX();
            anchorZ = dragon.getZ();
        }
        for (int attempt = 0; attempt < 12; attempt++) {
            int bx = Mth.floor(anchorX) + level.random.nextInt(25) - 12;
            int bz = Mth.floor(anchorZ) + level.random.nextInt(25) - 12;
            int by = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) + 1;
            if (by < 30 || by > 120) continue;
            teleportGuardianBack(guardian, bx + 0.5D, by + 0.1D, bz + 0.5D);
            return;
        }
        int by = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0) + 1;
        teleportGuardianBack(guardian, 0.5D, Math.max(by, 60), 0.5D);
    }

    private static void teleportGuardianBack(EnderGuardianEntity guardian, double x, double y, double z) {
        guardian.teleportTo(x, y, z);
        guardian.setDeltaMovement(Vec3.ZERO);
        guardian.fallDistance = 0.0D;
        EndReverie.logInfo("[Guardian] rescued fallen end guardian id=" + guardian.getId()
            + " -> " + String.format(Locale.ROOT, "%.1f,%.1f,%.1f", x, y, z));
    }

    /** 护盾状态下命中反馈：格挡音效 + 少量符文粒子 */
    private static void shieldBlockFeedback(ServerLevel level, LivingEntity target) {
        double cy = target.getY() + target.getBbHeight() * 0.5D;
        level.playSound(null, target.getX(), cy, target.getZ(),
            SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 0.7F, 0.95F + level.random.nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.ENCHANT, target.getX(), cy, target.getZ(),
            6, Math.max(0.4D, target.getBbWidth() * 0.4D), Math.max(0.4D, target.getBbHeight() * 0.3D),
            Math.max(0.4D, target.getBbWidth() * 0.4D), 0.3D);
    }

    /** 射向锁血护盾的弹射物：反弹回去（由 mixin/ProjectileShieldDeflectMixin 调用） */
    public static boolean bounceFromShield(Entity hit, net.minecraft.world.entity.projectile.Projectile projectile) {
        if (!(projectile.level() instanceof ServerLevel level)) return false;
        LivingEntity bearer = resolveShieldBearer(hit, level);
        if (bearer == null) return false;
        if (projectile.getOwner() == bearer) return false;

        Vec3 pos = projectile.position();
        Vec3 away = pos.subtract(bearer.getBoundingBox().getCenter());
        Vec3 motion = projectile.getDeltaMovement();
        if (away.lengthSqr() < 1.0E-4D) away = motion.scale(-1.0D);
        if (away.lengthSqr() < 1.0E-4D) away = new Vec3(0.0D, 1.0D, 0.0D);
        away = away.normalize();
        double speed = Math.max(0.6D, motion.length());
        projectile.setDeltaMovement(away.scale(speed * 0.85D).add(0.0D, 0.22D, 0.0D));
        projectile.hurtMarked = true;

        level.playSound(null, pos.x, pos.y, pos.z,
            SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0F, 0.9F + level.random.nextFloat() * 0.25F);
        level.sendParticles(ParticleTypes.ENCHANT, pos.x, pos.y, pos.z, 12, 0.25D, 0.25D, 0.25D, 0.35D);
        return true;
    }

    public static LivingEntity resolveShieldBearer(Entity hit, ServerLevel level) {
        if (hit instanceof EnderDragonPart part) {
            return isDragonShielded(part.parentMob, level) ? part.parentMob : null;
        }
        if (hit instanceof EnderDragon dragon) {
            return isDragonShielded(dragon, level) ? dragon : null;
        }
        if (hit instanceof EnderGuardianEntity guardian) {
            return isGuardianShielded(guardian, level) ? guardian : null;
        }
        return null;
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
