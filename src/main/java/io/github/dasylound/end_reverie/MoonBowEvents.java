package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 蟾宫望月夺云的战斗闭环：
 * - 自带无限附魔（自动补齐，不消耗箭矢）
 * - 三发齐射：中箭命中敌人后，两侧散射箭锁定该目标并制导
 * - 夜晚伤害翻倍；白天火矢 II（命中目标燃烧 4 秒），侧箭击退二
 * - 左键钩锁箭 50 格钉墙并固定自身，再次左键取消固定
 */
public final class MoonBowEvents {

    public static final String VOLLEY_KEY = "end_reverie_moon_volley";
    public static final String ROLE_KEY = "end_reverie_moon_role";
    public static final String DAMAGE_KEY = "end_reverie_moon_damage";

    private static final int LOCK_TICKS = 100;
    private static final int CLICK_COOLDOWN_TICKS = 6;
    private static final double HOOK_RANGE = 50.0D;
    private static final int PULL_TICKS = 40;
    private static final double PULL_ARRIVE_DIST = 0.9D;
    private static final double PULL_MAX_SPEED = 4.5D;
    private static final double UNPIN_DIST = 2.5D;
    private static final double HOMING_SNAP_DIST = 1.5D;

    private static final Map<UUID, HookState> HOOK_ANCHORS = new HashMap<>();
    private static final Map<UUID, LockEntry> VOLLEY_LOCKS = new HashMap<>();
    private static final Map<UUID, Long> LAST_CLICK = new HashMap<>();
    private static volatile long lastClientClickMs = 0L;
    private static volatile long lastClientJumpMs = 0L;
    private static boolean prevAttackDown = false;
    private static boolean prevJumpDown = false;

    private record HookState(Vec3 anchor, long pullUntil, boolean pulling) {}
    private record LockEntry(UUID targetId, long expireTick) {}

    private MoonBowEvents() {}

    private static UUID parseVolley(Arrow arrow) {
        String raw = arrow.getPersistentData().getString(VOLLEY_KEY).orElse("");
        if (raw.isEmpty()) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 黄昏（12500）至黎明（23500）视为夜晚，其余为白天。 */
    public static boolean isNight(Level level) {
        long t = level.getDayTime() % 24000L;
        return t >= 12500L && t < 23500L;
    }

    private static boolean isHoldingBow(Player player) {
        return player.getMainHandItem().is(EndReverie.MOON_PALACE_BOW.get())
            || player.getOffhandItem().is(EndReverie.MOON_PALACE_BOW.get());
    }

    /** 给背包/手持中的月宫弓补上自带无限附魔（附魔光效同步，永不消耗箭）。 */
    public static void ensureInfinity(Player player) {
        net.minecraft.core.HolderLookup.RegistryLookup<Enchantment> lookup =
            player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        Holder<Enchantment> infinity = lookup.get(Enchantments.INFINITY).orElse(null);
        if (infinity == null) return;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(EndReverie.MOON_PALACE_BOW.get())
                && stack.getEnchantments().getLevel(infinity) <= 0) {
                stack.enchant(infinity, 1);
            }
        }
    }

    // ==================== 左键钩锁 ====================

    /** 客户端输入边沿检测：左键发钩锁/取消信号，跳跃发脱离固定信号。 */
    public static void onClientPostTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean uiOpen = mc.screen != null;
        if (mc.player != null && mc.level != null && isHoldingBow(mc.player)
            && mc.level.getGameTime() % 2L == 0L) {
            spawnHandParticles(mc.player);
        }
        boolean attackDown = !uiOpen && mc.options.keyAttack.isDown();
        boolean attackPressed = attackDown && !prevAttackDown;
        prevAttackDown = attackDown;
        if (attackPressed && mc.player != null && isHoldingBow(mc.player)) {
            long now = System.currentTimeMillis();
            if (now - lastClientClickMs >= 80L) {
                lastClientClickMs = now;
                MoonBowNetwork.sendToServer(MoonBowNetwork.MODE_LEFT_CLICK);
            }
        }
        boolean jumpDown = !uiOpen && mc.options.keyJump.isDown();
        boolean jumpPressed = jumpDown && !prevJumpDown;
        prevJumpDown = jumpDown;
        if (jumpPressed && mc.player != null) {
            long now = System.currentTimeMillis();
            if (now - lastClientJumpMs >= 120L) {
                lastClientJumpMs = now;
                MoonBowNetwork.sendToServer(MoonBowNetwork.MODE_JUMP);
            }
        }
    }

    /** 服务端统一裁决左键与跳跃输入。 */
    public static void handleInput(ServerPlayer player, int mode) {
        if (mode == MoonBowNetwork.MODE_JUMP) {
            if (HOOK_ANCHORS.containsKey(player.getUUID())) {
                unpinPlayer(player.level(), player, true);
            }
            return;
        }
        if (mode != MoonBowNetwork.MODE_LEFT_CLICK) return;
        ServerLevel level = (ServerLevel) player.level();
        long now = level.getGameTime();
        Long last = LAST_CLICK.get(player.getUUID());
        if (last != null && now - last < CLICK_COOLDOWN_TICKS) return;
        LAST_CLICK.put(player.getUUID(), now);

        if (HOOK_ANCHORS.containsKey(player.getUUID())) {
            unpinPlayer(level, player, false);
            return;
        }
        if (!isHoldingBow(player)) return;

        // 服务端准星射线直接判定钩锁落点，不依赖投射物实体飞行/碰撞回调
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(HOOK_RANGE));

        ClipContext blockCtx = new ClipContext(eye, end,
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        BlockHitResult blockHit = level.clip(blockCtx);
        Vec3 hit = blockHit.getType() == HitResult.Type.BLOCK
            ? blockHit.getLocation() : end;
        double bestDist = blockHit.getType() == HitResult.Type.BLOCK
            ? eye.distanceTo(hit) : HOOK_RANGE;
        Direction hitDir = blockHit.getType() == HitResult.Type.BLOCK
            ? blockHit.getDirection() : Direction.UP;

        AABB sweep = new AABB(eye, end).inflate(0.5D);
        for (Entity candidate : level.getEntities(player, sweep,
            e -> e != player && e.isAlive() && !e.isSpectator())) {
            Optional<Vec3> hitOpt = candidate.getBoundingBox().clip(eye, end);
            if (hitOpt.isEmpty()) continue;
            Vec3 point = hitOpt.get();
            double d = eye.distanceTo(point);
            if (d < bestDist) {
                bestDist = d;
                hit = point;
                hitDir = Direction.UP;
            }
        }

        if (bestDist >= HOOK_RANGE - 0.01D && blockHit.getType() != HitResult.Type.BLOCK) {
            EndReverie.logInfo("[MoonBow] hook fired but no hit within " + HOOK_RANGE + " blocks");
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.35F, 1.6F);
            return;
        }

        Vec3 anchor = findSafeAnchor(level, hit, hitDir, player);
        pinPlayer(level, player, anchor);
        spawnHookTrail(level, eye, hit);
        EndReverie.logInfo("[MoonBow] hook hit=" + hit + " anchor=" + anchor);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.55F, 1.45F);

        ItemStack bow = player.getMainHandItem().is(EndReverie.MOON_PALACE_BOW.get())
            ? player.getMainHandItem() : player.getOffhandItem();
        bow.hurtAndBreak(1, player, player.getUsedItemHand());
    }

    /** 沿准星发光轨迹，让钩锁出手肉眼可见。 */
    private static void spawnHookTrail(ServerLevel level, Vec3 eye, Vec3 hit) {
        int steps = 24;
        for (int i = 1; i <= steps; i++) {
            Vec3 p = eye.lerp(hit, i / (double) steps);
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 2,
                0.04D, 0.04D, 0.04D, 0.0D);
        }
    }

    /** 在命中面外侧寻找不卡墙的落脚点（脚底坐标），优先贴近命中点。 */
    private static Vec3 findSafeAnchor(ServerLevel level, Vec3 hit, Direction dir, Player player) {
        Vec3 outward = hit.add(dir.getStepX() * 0.8D, dir.getStepY() * 0.8D, dir.getStepZ() * 0.8D);
        double[] yOffsets = {-0.9D, -0.6D, -0.3D, 0.0D, 0.3D, 0.6D, 1.0D, -1.3D, 1.5D};
        double[] xs = {0.0D, 0.45D, -0.45D};
        double[] zs = {0.0D, 0.45D, -0.45D};
        for (double dy : yOffsets) {
            for (double dx : xs) {
                for (double dz : zs) {
                    Vec3 feet = new Vec3(outward.x + dx, hit.y + dy, outward.z + dz);
                    AABB box = player.getBoundingBox().move(feet.subtract(player.position()));
                    if (level.noCollision(box)) return feet;
                }
            }
        }
        return outward;
    }

    /** 钩锁命中：进入向锚点的牵引阶段（不是瞬间冻结）。 */
    public static void pinPlayer(ServerLevel level, Player player, Vec3 anchor) {
        HOOK_ANCHORS.put(player.getUUID(),
            new HookState(anchor, level.getGameTime() + PULL_TICKS, true));
        player.setNoGravity(true);
        player.resetFallDistance();
        level.playSound(null, anchor.x, anchor.y, anchor.z,
            SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.7F, 1.1F);
    }

    /** 解除钩锁：恢复重力；jump=true 时给一次向上起跳初速，绝不吞跳跃键。 */
    public static void unpinPlayer(Level level, Player player, boolean jump) {
        if (HOOK_ANCHORS.remove(player.getUUID()) != null) {
            player.setNoGravity(false);
            if (jump) {
                player.setDeltaMovement(player.getDeltaMovement().x, 0.55D,
                    player.getDeltaMovement().z);
                player.resetFallDistance();
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.6F, 1.2F);
        }
    }

    /** 每 tick 推进牵引/维持贴墙固定，但不再锁死玩家速度与高度。 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level() instanceof ServerLevel serverLevel) {
            HookState state = HOOK_ANCHORS.get(player.getUUID());
            if (state != null) {
                if (!player.isAlive()) {
                    HOOK_ANCHORS.remove(player.getUUID());
                    player.setNoGravity(false);
                } else {
                    Vec3 to = state.anchor().subtract(player.position());
                    double dist = to.length();
                    if (state.pulling()) {
                        player.setNoGravity(true);
                        if (dist < PULL_ARRIVE_DIST || serverLevel.getGameTime() > state.pullUntil()) {
                            player.setDeltaMovement(Vec3.ZERO);
                            player.setPos(state.anchor());
                            HOOK_ANCHORS.put(player.getUUID(),
                                new HookState(state.anchor(), 0L, false));
                        } else {
                            double speed = Math.min(PULL_MAX_SPEED, Math.max(0.9D, dist * 0.45D));
                            player.setDeltaMovement(to.normalize().scale(speed));
                            player.resetFallDistance();
                        }
                    } else {
                        // 固定态：允许自由跳跃与改变高度；只做温和贴合，不覆盖主动移动
                        player.setNoGravity(true);
                        if (dist > UNPIN_DIST || player.getDeltaMovement().y > 0.25D) {
                            unpinPlayer(serverLevel, player, false);
                        } else if (dist > 0.75D && player.getDeltaMovement().lengthSqr() < 0.04D) {
                            player.setDeltaMovement(to.normalize().scale(0.35D));
                        }
                    }
                }
            }
            if (player.tickCount % 20 == 0 && isHoldingBow(player)) {
                ensureInfinity(player);
            }
        }
    }

    private static void spawnHandParticles(Player player) {
        Level level = player.level();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 right = look.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        Vec3 up = right.cross(look).normalize();
        Vec3 center = player.getEyePosition().add(look.scale(0.45D)).add(up.scale(-0.20D));
        for (int i = 0; i < 2; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double r = 0.15D + level.getRandom().nextDouble() * 0.25D;
            Vec3 pos = center.add(right.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
            level.addParticle(ParticleTypes.END_ROD, pos.x, pos.y, pos.z,
                0.0D, 0.06D, 0.0D);
        }
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) {
            HOOK_ANCHORS.remove(player.getUUID());
            player.setNoGravity(false);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HOOK_ANCHORS.remove(event.getEntity().getUUID());
        LAST_CLICK.remove(event.getEntity().getUUID());
        event.getEntity().setNoGravity(false);
    }

    // ==================== 三发箭锁定与命中特效 ====================

    /** 中心箭命中后登记锁目标；两侧箭锁定后制导，白天附加火矢 II，侧箭击退二。 */
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof Arrow arrow)) return;
        UUID volleyId = parseVolley(arrow);
        if (volleyId == null) return;
        Level level = arrow.level();
        if (!(level instanceof ServerLevel serverLevel)) return;
        int role = arrow.getPersistentData().getInt(ROLE_KEY).orElse(0);

        HitResult ray = event.getRayTraceResult();
        if (ray instanceof EntityHitResult entityHit
            && entityHit.getEntity() instanceof LivingEntity target
            && target.isAlive()) {
            if (role == 0) {
                VOLLEY_LOCKS.put(volleyId, new LockEntry(target.getUUID(),
                    serverLevel.getGameTime() + LOCK_TICKS));
            } else {
                applyKnockbackTwo(arrow, target);
            }
            if (!isNight(level)) {
                target.setRemainingFireTicks(80);
            }
        }
    }

    /** 服务端每 tick：两侧箭朝已锁定目标制导，近距直接结算命中。 */
    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        Level level = event.level();
        if (!(level instanceof ServerLevel serverLevel)) return;
        long now = serverLevel.getGameTime();

        Iterator<Map.Entry<UUID, LockEntry>> it = VOLLEY_LOCKS.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expireTick() < now) it.remove();
        }

        List<? extends Arrow> arrows = serverLevel.getEntities(
            EntityTypeTest.forClass(Arrow.class),
            a -> a.isAlive() && a.getPersistentData().getInt(ROLE_KEY).orElse(0) != 0
                && a.getPersistentData().contains(VOLLEY_KEY));
        if (arrows.isEmpty()) return;

        for (Arrow arrow : arrows) {
            UUID volleyId = parseVolley(arrow);
            LockEntry lock = volleyId == null ? null : VOLLEY_LOCKS.get(volleyId);
            if (lock == null) continue;
            Entity found = serverLevel.getEntity(lock.targetId());
            if (!(found instanceof LivingEntity target) || !target.isAlive()
                || target == arrow.getOwner()) continue;

            Vec3 from = arrow.position();
            Vec3 to = target.getBoundingBox().getCenter();
            if (!hasLineOfSight(serverLevel, from, to, arrow.getOwner())) continue;

            Vec3 dir = to.subtract(from);
            double dist = dir.length();
            if (dist < HOMING_SNAP_DIST) {
                resolveDirectHit(serverLevel, arrow, target);
                continue;
            }
            Vec3 motion = arrow.getDeltaMovement();
            double speed = Math.max(2.0D, motion.length());
            arrow.lerpMotion(dir.normalize().scale(speed));
        }
    }

    /** 近距制导命中：按箭矢当前伤害直接结算，并附带击退二与白天火矢 II。 */
    private static void resolveDirectHit(ServerLevel level, Arrow arrow, LivingEntity target) {
        Entity owner = arrow.getOwner();
        double damage = arrow.getPersistentData().getDoubleOr(DAMAGE_KEY,
            isNight(level) ? 10.0D : 5.0D);
        target.hurtServer(level, level.damageSources().arrow(arrow, owner), (float) damage);
        applyKnockbackTwo(arrow, target);
        if (!isNight(level)) {
            target.setRemainingFireTicks(80);
        }
        for (int i = 0; i < 10; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2.0D;
            level.addParticle(ParticleTypes.END_ROD,
                target.getX(), target.getY() + 1.0D, target.getZ(),
                Math.cos(a) * 0.25D, 0.2D, Math.sin(a) * 0.25D);
        }
        arrow.discard();
    }

    /** 击退二：沿箭矢水平方向把目标强力击退。 */
    private static void applyKnockbackTwo(Arrow arrow, LivingEntity target) {
        Vec3 dir = arrow.getDeltaMovement();
        double len = Math.hypot(dir.x, dir.z);
        double dx = len > 0.001D ? -dir.x / len : 0.0D;
        double dz = len > 0.001D ? -dir.z / len : 0.0D;
        target.knockback(2.0D, dx, dz);
    }

    private static boolean hasLineOfSight(Level level, Vec3 from, Vec3 to, Entity owner) {
        ClipContext ctx = new ClipContext(from, to, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, owner);
        BlockHitResult hit = level.clip(ctx);
        return hit.getType() == HitResult.Type.MISS;
    }
}
