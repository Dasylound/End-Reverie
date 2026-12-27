package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.MoonPalaceBowItem;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 蟾宫望月夺云的战斗闭环：
 * - 自带无限附魔（不消耗背包箭矢）
 * - 左键：直接快速射出一发带击退的箭，不消耗耐久
 * - 右键长按蓄力：发射钩爪，快速位移并消耗 1 点耐久；跳跃可随时脱离
 * - 夜晚伤害翻倍；白天火矢 II（命中目标燃烧 4 秒）
 * - 粒子已压到最低，不遮挡视野
 */
public final class MoonBowEvents {

    public static final String VOLLEY_KEY = "end_reverie_moon_volley";
    public static final String ROLE_KEY = "end_reverie_moon_role";
    public static final String DAMAGE_KEY = "end_reverie_moon_damage";

    private static final double HOOK_RANGE = 50.0D;
    private static final int PULL_TICKS = 30;
    private static final double PULL_ARRIVE_DIST = 1.0D;
    /** 每 tick 服务端权威推进的格数（约 48 格/秒）。 */
    private static final double PULL_STEP = 2.4D;
    private static final long HOOK_MIN_CHARGE_MS = 220L;
    private static final long HOOK_AUTO_FIRE_MS = 700L;

    private static final Map<UUID, HookState> HOOK_ANCHORS = new HashMap<>();
    private static final Map<UUID, Long> HOOK_CHARGE_START = new HashMap<>();

    private static boolean prevAttackDown = false;
    private static boolean prevUseDown = false;
    private static boolean prevJumpDown = false;
    private static long hookChargeStartMs = 0L;
    private static boolean hookChargeFired = false;
    private static volatile long lastClientJumpMs = 0L;

    private record HookState(Vec3 anchor, long pullUntil) {}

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

    public static boolean isHoldingBow(Player player) {
        return player.getMainHandItem().is(EndReverie.MOON_PALACE_BOW.get())
            || player.getOffhandItem().is(EndReverie.MOON_PALACE_BOW.get());
    }

    private static InteractionHand bowHand(Player player) {
        return player.getMainHandItem().is(EndReverie.MOON_PALACE_BOW.get())
            ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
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

    /** 取消左键附带的原版近战伤害，左键只负责快射一箭。 */
    public static boolean onAttackEntity(AttackEntityEvent event) {
        return isHoldingBow(event.getEntity());
    }

    // ==================== 客户端输入边沿 ====================

    /** 左键=快射；右键长按=蓄力钩爪；跳跃=脱离钩锁。 */
    public static void onClientPostTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean uiOpen = mc.screen != null;
        boolean holding = mc.player != null && isHoldingBow(mc.player);
        if (uiOpen || !holding) {
            prevAttackDown = false;
            prevUseDown = false;
            prevJumpDown = false;
            hookChargeStartMs = 0L;
            hookChargeFired = false;
            return;
        }

        boolean attackDown = mc.options.keyAttack.isDown();
        if (attackDown && !prevAttackDown) {
            MoonBowNetwork.sendToServer(MoonBowNetwork.MODE_LEFT_CLICK);
        }
        prevAttackDown = attackDown;

        boolean useDown = mc.options.keyUse.isDown();
        long now = System.currentTimeMillis();
        if (useDown && !prevUseDown) {
            hookChargeStartMs = now;
            hookChargeFired = false;
            MoonBowNetwork.sendToServer(MoonBowNetwork.MODE_HOOK_CHARGE_START);
        } else if (useDown && !hookChargeFired
            && now - hookChargeStartMs >= HOOK_AUTO_FIRE_MS) {
            hookChargeFired = true;
            MoonBowNetwork.sendToServer(MoonBowNetwork.MODE_HOOK_RELEASE);
        } else if (!useDown && prevUseDown && !hookChargeFired
            && now - hookChargeStartMs >= HOOK_MIN_CHARGE_MS) {
            hookChargeFired = true;
            MoonBowNetwork.sendToServer(MoonBowNetwork.MODE_HOOK_RELEASE);
        }
        if (!useDown) {
            hookChargeStartMs = 0L;
            hookChargeFired = false;
        }
        prevUseDown = useDown;

        boolean jumpDown = mc.options.keyJump.isDown();
        if (jumpDown && !prevJumpDown) {
            long jumpNow = System.currentTimeMillis();
            if (jumpNow - lastClientJumpMs >= 120L) {
                lastClientJumpMs = jumpNow;
                MoonBowNetwork.sendToServer(MoonBowNetwork.MODE_JUMP);
            }
        }
        prevJumpDown = jumpDown;
    }

    // ==================== 服务端裁决 ====================

    /** 服务端统一裁决左键快射、右键钩爪蓄力与跳跃脱离。 */
    public static void handleInput(ServerPlayer player, int mode) {
        if (mode == MoonBowNetwork.MODE_JUMP) {
            if (HOOK_ANCHORS.containsKey(player.getUUID())) {
                unpinPlayer(player.level(), player, true);
            }
            return;
        }
        if (!isHoldingBow(player)) return;
        ServerLevel level = (ServerLevel) player.level();

        if (mode == MoonBowNetwork.MODE_LEFT_CLICK) {
            MoonPalaceBowItem.fireQuickArrow(level, player,
                player.getItemInHand(bowHand(player)));
            return;
        }

        if (mode == MoonBowNetwork.MODE_HOOK_CHARGE_START) {
            HOOK_CHARGE_START.put(player.getUUID(), level.getGameTime());
            return;
        }

        if (mode != MoonBowNetwork.MODE_HOOK_RELEASE) return;
        Long started = HOOK_CHARGE_START.remove(player.getUUID());
        if (started == null || level.getGameTime() - started < 4L) return;
        fireHook(level, player);
    }

    /** 服务端准星射线直接判定钩锁落点，牵引玩家快速位移并消耗 1 点耐久。 */
    private static void fireHook(ServerLevel level, ServerPlayer player) {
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
        HOOK_ANCHORS.put(player.getUUID(),
            new HookState(anchor, level.getGameTime() + PULL_TICKS));
        player.resetFallDistance();
        spawnHookTrail(level, eye, hit);
        EndReverie.logInfo("[MoonBow] hook hit=" + hit + " anchor=" + anchor
            + " pull start from=" + player.position());

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.55F, 1.45F);

        InteractionHand hand = bowHand(player);
        player.getItemInHand(hand).hurtAndBreak(1, player, hand);
    }

    /** 极稀疏的钩锁轨迹提示，不铺满屏幕、不挡视野。 */
    private static void spawnHookTrail(ServerLevel level, Vec3 eye, Vec3 hit) {
        for (int i = 1; i <= 4; i++) {
            Vec3 p = eye.lerp(hit, i / 5.0D);
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1,
                0.02D, 0.02D, 0.02D, 0.0D);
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

    /** 兼容旧钩锁投射物入口。 */
    public static void pinPlayer(ServerLevel level, Player player, Vec3 anchor) {
        HOOK_ANCHORS.put(player.getUUID(),
            new HookState(anchor, level.getGameTime() + PULL_TICKS));
        player.resetFallDistance();
    }

    /** 解除钩锁；jump=true 时把向上初速显式同步给客户端，绝不吞跳跃键。 */
    public static void unpinPlayer(Level level, Player player, boolean jump) {
        if (HOOK_ANCHORS.remove(player.getUUID()) != null) {
            if (jump) {
                player.setDeltaMovement(player.getDeltaMovement().x, 0.55D,
                    player.getDeltaMovement().z);
                player.resetFallDistance();
                if (player instanceof ServerPlayer sp && sp.connection != null) {
                    sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
                }
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.6F, 1.2F);
        }
    }

    /**
     * 服务端权威位移：setPos + ClientboundPlayerPositionPacket。
     * 主玩家的位置由客户端上报包主导，只改 setDeltaMovement 会被客户端覆盖，
     * 必须显式下发位置包，客户端才会跟着移动。
     */
    private static void forceMove(Player player, Vec3 pos) {
        player.setPos(pos);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        if (player instanceof ServerPlayer sp && sp.connection != null) {
            sp.connection.teleport(pos.x, pos.y, pos.z, sp.getYRot(), sp.getXRot());
        }
    }

    /** 每 tick 强制推进一小步；抵达锚点立即结束，不锁高度、不吞跳跃。 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level() instanceof ServerLevel serverLevel) {
            HookState state = HOOK_ANCHORS.get(player.getUUID());
            if (state != null) {
                if (!player.isAlive()) {
                    HOOK_ANCHORS.remove(player.getUUID());
                } else {
                    Vec3 cur = player.position();
                    Vec3 to = state.anchor().subtract(cur);
                    double dist = to.length();
                    boolean done = dist < PULL_ARRIVE_DIST
                        || serverLevel.getGameTime() > state.pullUntil();
                    Vec3 next = done ? state.anchor()
                        : cur.add(to.normalize().scale(Math.min(PULL_STEP, dist)));
                    forceMove(player, next);
                    if (done) {
                        EndReverie.logInfo("[MoonBow] pull done pos=" + player.position()
                            + " dist=" + dist);
                        unpinPlayer(serverLevel, player, false);
                    }
                }
            }
            if (player.tickCount % 20 == 0 && isHoldingBow(player)) {
                ensureInfinity(player);
            }
        }
    }

    /** 每 20 tick 补齐自带无限附魔。 */
    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        Level level = event.level();
        if (!(level instanceof ServerLevel) || level.getGameTime() % 20L != 0L) return;
        for (Player player : level.players()) {
            if (isHoldingBow(player)) ensureInfinity(player);
        }
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) {
            HOOK_ANCHORS.remove(player.getUUID());
            HOOK_CHARGE_START.remove(player.getUUID());
            player.setNoGravity(false);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HOOK_ANCHORS.remove(event.getEntity().getUUID());
        HOOK_CHARGE_START.remove(event.getEntity().getUUID());
        event.getEntity().setNoGravity(false);
    }

    // ==================== 单箭命中：击退二 + 白天火矢 II ====================

    /** 命中实体时施加击退二；白天附加火矢 II（燃烧 4 秒）。 */
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof Arrow arrow)) return;
        if (parseVolley(arrow) == null) return;
        HitResult ray = event.getRayTraceResult();
        if (!(ray instanceof EntityHitResult entityHit)) return;
        if (!(entityHit.getEntity() instanceof LivingEntity target) || !target.isAlive()) return;
        Level level = arrow.level();
        applyKnockbackTwo(arrow, target);
        if (!isNight(level)) {
            target.setRemainingFireTicks(80);
        }
    }

    /** 击退二：沿箭矢水平方向把目标强力击退。 */
    private static void applyKnockbackTwo(Arrow arrow, LivingEntity target) {
        Vec3 dir = arrow.getDeltaMovement();
        double len = Math.hypot(dir.x, dir.z);
        double dx = len > 0.001D ? -dir.x / len : 0.0D;
        double dz = len > 0.001D ? -dir.z / len : 0.0D;
        target.knockback(2.0D, dx, dz);
    }
}
