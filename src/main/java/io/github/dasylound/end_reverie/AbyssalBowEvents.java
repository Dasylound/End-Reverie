package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 渊海重弓的战斗闭环：
 * - 拉弓期间定身（移速归零、水平惯性清零）
 * - 重型箭无视目标 10 点护甲值（在护甲吸收前临时压低护甲属性，同 tick 末恢复）
 * - 重型箭附带水流拖尾，命中产生 3×3 方块破坏
 * - 命中敌人：减少 80% 移速 5 秒、流血 10 秒（每秒 2 点生命）、锁定 5 秒
 * - 锁定期间：只要无掩体阻挡，渊海重弓的箭必中目标；5 秒未命中则锁定失效
 * - 客户端拉弓时：水流从弓身朝箭矢方向汇聚
 */
public final class AbyssalBowEvents {

    public static final String ARROW_TAG = "end_reverie_abyssal_arrow";
    private static final String RESOLVED_TAG = "end_reverie_abyssal_resolved";
    private static final String LOCK_KEY = "end_reverie_abyssal_locked_until";

    public static final double ARROW_DAMAGE = 40.0D;
    public static final double ARMOR_PIERCE = 10.0D;
    private static final int SLOW_TICKS = 100;      // 5 秒
    private static final int BLEED_TICKS = 200;     // 10 秒
    private static final int LOCK_TICKS = 100;      // 5 秒
    private static final double LOCK_RANGE_SQ = 96.0D * 96.0D;
    private static final double HOMING_SNAP_DIST = 2.6D;

    /** 拉弓定身：ADD_MULTIPLIED_TOTAL -1.0 让最终移速为 0，不靠每 tick 清零速度硬扛输入 */
    private static final AttributeModifier ROOT = new AttributeModifier(
        EndReverie.id("abyssal_heavy_bow.root"), -1.0D,
        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    /** 破甲：与原版护甲减免公式叠加，等效于目标护甲值少 10 点（下限 0） */
    private static final AttributeModifier ARMOR_PIERCE_MODIFIER = new AttributeModifier(
        EndReverie.id("abyssal_heavy_bow.armor_pierce"), -ARMOR_PIERCE,
        AttributeModifier.Operation.ADD_VALUE);
    private static final Set<UUID> ARMOR_PIERCE_PENDING = ConcurrentHashMap.newKeySet();

    /** 锁定目标的服务端兜底表（目标 UUID -> 过期游戏时间），与实体 NBT 双保险 */
    private static final Map<UUID, Long> LOCKED_TARGETS = new ConcurrentHashMap<>();

    private AbyssalBowEvents() {}

    /** 拉弓时不能移动；松手或切换物品立刻解除定身。 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        boolean drawing = player.isUsingItem()
            && player.getUseItem().is(EndReverie.ABYSSAL_HEAVY_BOW.get());
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            boolean present = speed.hasModifier(ROOT.id());
            if (drawing && !present) {
                speed.addTransientModifier(ROOT);
            } else if (!drawing && present) {
                speed.removeModifier(ROOT.id());
            }
        }
        if (drawing) {
            Vec3 motion = player.getDeltaMovement();
            if (motion.x != 0.0D || motion.z != 0.0D) {
                player.setDeltaMovement(0.0D, motion.y, 0.0D);
            }
        }
    }

    /** 服务端每 tick：重型箭水流拖尾 + 锁定制导（无掩体必中）。 */
    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        Level level = event.level();
        if (!(level instanceof ServerLevel serverLevel)) return;
        long now = serverLevel.getGameTime();
        clearArmorPierce(serverLevel);
        if (!LOCKED_TARGETS.isEmpty()) {
            LOCKED_TARGETS.entrySet().removeIf(entry -> entry.getValue() <= now);
        }

        List<? extends Arrow> arrows = serverLevel.getEntities(
            EntityTypeTest.forClass(Arrow.class),
            arrow -> arrow.isAlive() && arrow.getPersistentData().getBoolean(ARROW_TAG).orElse(false)
                && !arrow.getPersistentData().getBoolean(RESOLVED_TAG).orElse(false));
        if (arrows.isEmpty()) return;

        for (Arrow arrow : arrows) {
            spawnWaterTrail(serverLevel, arrow);
            LivingEntity locked = findLockedTarget(serverLevel, arrow, now);
            if (locked == null) continue;

            Vec3 from = arrow.position();
            Vec3 to = locked.getBoundingBox().getCenter();
            if (!hasLineOfSight(serverLevel, from, to, arrow.getOwner())) continue;

            Vec3 dir = to.subtract(from);
            double dist = dir.length();
            if (dist < HOMING_SNAP_DIST) {
                resolveDirectHit(serverLevel, arrow, locked);
                continue;
            }
            Vec3 motion = arrow.getDeltaMovement();
            double speed = Math.max(3.0D, motion.length());
            arrow.setDeltaMovement(dir.normalize().scale(speed));
        }
    }

    /** 命中回调：附加减速、流血、5 秒锁定，并破坏命中点周围 3×3 方块。 */
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof Arrow arrow)) return;
        if (!arrow.getPersistentData().getBoolean(ARROW_TAG).orElse(false)) return;
        if (arrow.getPersistentData().getBoolean(RESOLVED_TAG).orElse(false)) return;
        Level level = arrow.level();
        if (!(level instanceof ServerLevel serverLevel)) return;

        HitResult ray = event.getRayTraceResult();
        Vec3 impactPos = ray.getLocation();
        if (ray instanceof EntityHitResult entityHit
            && entityHit.getEntity() instanceof LivingEntity target
            && target.isAlive()) {
            applyHitEffects(serverLevel, arrow, target);
        }
        BlockPos center = ray instanceof BlockHitResult blockHit
            ? blockHit.getBlockPos()
            : BlockPos.containing(impactPos);
        break3x3(serverLevel, center, arrow.getOwner());
        spawnWaterBurst(serverLevel, impactPos);
    }

    /**
     * 渊海重弓重型箭命中结算：
     * - 无视 10 点护甲：LivingHurtEvent 位于原版护甲吸收之前，临时压低护甲属性即可
     * - 同步写入 5 秒锁定、减速、流血：挂在伤害链路上，避免命中事件漏触发导致自动追踪失效
     */
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof Arrow arrow)) return;
        if (!arrow.getPersistentData().getBoolean(ARROW_TAG).orElse(false)) return;
        LivingEntity target = event.getEntity();
        AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
        if (armor != null && !armor.hasModifier(ARMOR_PIERCE_MODIFIER.id())) {
            armor.addTransientModifier(ARMOR_PIERCE_MODIFIER);
            ARMOR_PIERCE_PENDING.add(target.getUUID());
        }
        if (target.level() instanceof ServerLevel serverLevel) {
            applyHitEffects(serverLevel, arrow, target);
        }
    }

    /** 每 tick 末摘除临时破甲修饰器，避免影响其它来源的伤害。 */
    private static void clearArmorPierce(ServerLevel level) {
        if (ARMOR_PIERCE_PENDING.isEmpty()) return;
        for (UUID id : ARMOR_PIERCE_PENDING) {
            Entity entity = level.getEntity(id);
            if (entity == null) continue;
            if (entity instanceof LivingEntity living) {
                AttributeInstance armor = living.getAttribute(Attributes.ARMOR);
                if (armor != null && armor.hasModifier(ARMOR_PIERCE_MODIFIER.id())) {
                    armor.removeModifier(ARMOR_PIERCE_MODIFIER.id());
                }
            }
            ARMOR_PIERCE_PENDING.remove(id);
        }
    }

    /** 命中目标施加：80% 减速 5 秒、流血 10 秒、锁定 5 秒。 */
    private static void applyHitEffects(ServerLevel level, Arrow arrow, LivingEntity target) {
        if (arrow.getOwner() instanceof Player shooter
            && EndermanServantEntity.isOwnedServantOf(target, shooter.getUUID())) return;
        target.addEffect(new MobEffectInstance(EndReverie.ABYSSAL_SLOW.getHolder().orElseThrow(),
            SLOW_TICKS, 0, false, true));
        target.addEffect(new MobEffectInstance(EndReverie.BLEEDING.getHolder().orElseThrow(),
            BLEED_TICKS, 0, false, true));
        long expire = level.getGameTime() + LOCK_TICKS;
        target.getPersistentData().putLong(LOCK_KEY, expire);
        LOCKED_TARGETS.put(target.getUUID(), expire);
        spawnWaterBurst(level, target.getBoundingBox().getCenter());
    }

    /** 近距制导命中：直接结算 40 点伤害与全部效果，确保锁定后必中。 */
    private static void resolveDirectHit(ServerLevel level, Arrow arrow, LivingEntity target) {
        arrow.getPersistentData().putBoolean(RESOLVED_TAG, true);
        Entity owner = arrow.getOwner();
        target.hurtServer(level, level.damageSources().arrow(arrow, owner), (float) ARROW_DAMAGE);
        break3x3(level, BlockPos.containing(target.getBoundingBox().getCenter()), owner);
        spawnWaterBurst(level, target.getBoundingBox().getCenter());
        arrow.discard();
    }

    /** 以命中点为中心破坏水平 3×3 一层方块；基岩、屏障、传送门框架等不可破坏物豁免。 */
    private static void break3x3(ServerLevel level, BlockPos center, Entity owner) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos pos = center.offset(dx, 0, dz);
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || isProtected(state)) continue;
                if (state.getDestroySpeed(level, pos) < 0.0F) continue;
                level.destroyBlock(pos, false, owner instanceof Player player ? player : null);
            }
        }
    }

    private static boolean isProtected(BlockState state) {
        return state.is(Blocks.BEDROCK)
            || state.is(Blocks.BARRIER)
            || state.is(Blocks.END_PORTAL_FRAME)
            || state.is(Blocks.END_PORTAL)
            || state.is(Blocks.COMMAND_BLOCK)
            || state.is(Blocks.REPEATING_COMMAND_BLOCK)
            || state.is(Blocks.CHAIN_COMMAND_BLOCK)
            || state.is(Blocks.STRUCTURE_BLOCK)
            || state.is(Blocks.LIGHT);
    }

    /** 寻找 96 格内处于锁定期的敌人。 */
    private static LivingEntity findLockedTarget(ServerLevel level, Arrow arrow, long now) {
        Entity owner = arrow.getOwner();
        List<? extends LivingEntity> candidates = level.getEntities(
            EntityTypeTest.forClass(LivingEntity.class),
            e -> {
                if (!e.isAlive() || e == owner) return false;
                Long expire = LOCKED_TARGETS.get(e.getUUID());
                long nbtExpire = e.getPersistentData().getLong(LOCK_KEY).orElse(0L);
                return Math.max(nbtExpire, expire == null ? 0L : expire) > now;
            });
        LivingEntity best = null;
        double bestSq = LOCK_RANGE_SQ;
        for (LivingEntity target : candidates) {
            double d = target.distanceToSqr(arrow);
            if (d < bestSq) {
                bestSq = d;
                best = target;
            }
        }
        return best;
    }

    /** 只要起点到目标中心之间没有方块碰撞，就视为无掩体。 */
    private static boolean hasLineOfSight(Level level, Vec3 from, Vec3 to, Entity owner) {
        ClipContext ctx = new ClipContext(from, to, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, owner);
        BlockHitResult hit = level.clip(ctx);
        return hit.getType() == HitResult.Type.MISS;
    }

    /** 箭矢飞行时的水流拖尾（服务端广播给附近玩家）。 */
    private static void spawnWaterTrail(ServerLevel level, Arrow arrow) {
        Vec3 motion = arrow.getDeltaMovement();
        if (motion.lengthSqr() < 0.01D) return;
        Vec3 back = motion.normalize().scale(-0.35D);
        Vec3 pos = arrow.position();
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.SPLASH,
                pos.x + back.x * (i + 1), pos.y + back.y * (i + 1), pos.z + back.z * (i + 1),
                back.x * 0.3D, back.y * 0.3D + 0.05D, back.z * 0.3D);
        }
    }

    /** 命中处水花迸溅。 */
    private static void spawnWaterBurst(ServerLevel level, Vec3 pos) {
        for (int i = 0; i < 18; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = 0.25D + level.getRandom().nextDouble() * 0.85D;
            double speed = 0.15D + level.getRandom().nextDouble() * 0.45D;
            level.addParticle(ParticleTypes.SPLASH,
                pos.x + Math.cos(angle) * radius, pos.y, pos.z + Math.sin(angle) * radius,
                Math.cos(angle) * speed, 0.25D + level.getRandom().nextDouble() * 0.5D,
                Math.sin(angle) * speed);
        }
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_SPLASH,
            SoundSource.PLAYERS, 0.6F, 1.2F);
    }

    /** 客户端：拉弓时弓身有水流朝箭矢方向汇聚。 */
    public static void onClientPostTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) return;
        if (!player.isUsingItem() || !player.getUseItem().is(EndReverie.ABYSSAL_HEAVY_BOW.get())) return;

        Vec3 look = player.getViewVector(1.0F);
        Vec3 right = look.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        Vec3 up = right.cross(look).normalize();
        // 弓身在视线前方略偏下，水流沿瞄准方向汇向箭尖
        Vec3 anchor = player.getEyePosition().add(look.scale(0.40D)).add(up.scale(-0.22D));
        for (int i = 0; i < 6; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = 0.10D + level.getRandom().nextDouble() * 0.30D;
            double along = -0.25D + level.getRandom().nextDouble() * 0.50D;
            Vec3 start = anchor.add(right.scale(Math.cos(angle) * radius))
                .add(up.scale(Math.sin(angle) * radius))
                .add(look.scale(along));
            double speed = 0.9D + level.getRandom().nextDouble() * 1.0D;
            level.addParticle(ParticleTypes.SPLASH, start.x, start.y, start.z,
                look.x * speed, look.y * speed + 0.04D, look.z * speed);
        }
    }
}
