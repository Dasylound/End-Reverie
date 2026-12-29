package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 龙息剑 / 龙息鳞刃·孪生恐惧 全部战斗机制：
 *
 * <p>龙息剑：15 点近战 + 5 点龙息魔法伤害，耐久 1200。
 * <p>孪生恐惧：基础 10 点 × 每次攻击双击、3 秒龙息阴燃（4 点魔法/秒，水牛奶不可清除，
 * 携带者对我方使用者伤害 -30%）、右键 5 秒 CD 直线龙息弹 + 10 秒 4×4 龙息（伤害同
 * 末影龙龙息 6 点/秒、移速 -50%、护甲与免伤 -20%、我方免疫、直击额外 10 点）、
 * 下蹲格挡成功消耗 5 点耐久并 5 秒无法再格挡，同时开启 5 秒左/右互斥强化：
 * 先左键则每击回 2 血；先右键则龙息弹命中后地下钻出岩浆块龙头造成 60 点伤害。
 */
public final class TwinTerrorEvents {

    public static final float DRAGON_SWORD_DAMAGE = 15.0F;
    public static final float DRAGON_SWORD_MAGIC_DAMAGE = 5.0F;
    public static final float TWIN_BASE_DAMAGE = 10.0F;
    public static final float BOLT_DIRECT_DAMAGE = 10.0F;
    public static final float ZONE_DAMAGE_PER_SECOND = 6.0F; // 原版末影龙龙息：瞬伤 0 级 = 6
    public static final float BITE_DAMAGE = 60.0F;
    public static final float SMOLDER_DAMAGE_REDUCTION = 0.30F;
    public static final float ZONE_DAMAGE_WEAKEN = 0.20F;
    public static final float GUARD_HEAL = 2.0F;

    public static final int BOLT_COOLDOWN_TICKS = 100;  // 5 秒
    public static final int GUARD_COOLDOWN_TICKS = 100; // 5 秒
    public static final int EMPOWER_TICKS = 100;        // 5 秒
    public static final int GUARD_DURABILITY_COST = 5;
    public static final int ZONE_DURATION_TICKS = 200;  // 10 秒
    public static final int ZONE_HALF_WIDTH = 2;        // 4×4
    public static final int BITE_TICKS = 34;

    private static final int CHOICE_NONE = 0;
    private static final int CHOICE_LEFT = 1;
    private static final int CHOICE_RIGHT = 2;

    /** 玩家格挡冷却 / 强化窗口 / 左右选择（互斥）。 */
    private record GuardState(long cooldownUntil, long empowerUntil, int choice) {}
    private record ZoneState(UUID cloudId, UUID ownerId, Vec3 center, long expireTick) {}
    private record BiteState(UUID ownerId, LivingEntity target, long startTick,
                             Map<BlockPos, BlockState> original, List<BlockPos> parts,
                             boolean bitten) {}

    private static final Map<UUID, Long> BOLT_COOLDOWN = new HashMap<>();
    private static final Map<UUID, GuardState> GUARDS = new HashMap<>();
    private static final Map<UUID, ZoneState> ZONES = new LinkedHashMap<>();
    private static final List<BiteState> BITES = new ArrayList<>();
    /** 防止额外双击 / 龙息附伤递归触发本监听器。 */
    private static final ThreadLocal<Boolean> IN_BONUS_HIT = ThreadLocal.withInitial(() -> false);

    private TwinTerrorEvents() {}

    // ==================== 友军判定 ====================

    /**
     * 我方单位：使用者本人、其末影仆从 / 狂暴仆从、缔结契约的吸血鬼及召唤物，
     * 以及 /stop @ 标记为友方的玩家。龙息领域与龙息弹均不伤害他们。
     */
    public static boolean isFriendlyTo(UUID ownerId, @Nullable LivingEntity candidate) {
        if (ownerId == null || candidate == null || !candidate.isAlive()) return false;
        if (candidate instanceof Player p && p.getUUID().equals(ownerId)) return true;
        if (EndermanServantEntity.isOwnedServantOf(candidate, ownerId)) return true;
        if (candidate instanceof LowerVampireEntity minion && minion.isAlignedTo(ownerId)) return true;
        if (candidate instanceof BloodthirstyBatEntity bat && bat.isAlignedTo(ownerId)) return true;

        if (candidate.level() instanceof ServerLevel server) {
            Player owner = server.getPlayerByUUID(ownerId);
            if (owner != null) {
                for (AdvancedVampireEntity vampire : server.getEntitiesOfClass(
                        AdvancedVampireEntity.class, VampireAllegiance.WORLD_BOX)) {
                    if (!vampire.isBoundTo(owner)) continue;
                    if (vampire == candidate || vampire.isBoundPlayer(candidate)
                        || vampire.getFriendlyPlayers().contains(candidate.getUUID())) return true;
                }
            }
        }
        return false;
    }

    private static boolean isHoldingTwin(Player player) {
        return player.getMainHandItem().is(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get())
            || player.getOffhandItem().is(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get());
    }

    private static @Nullable MobEffectInstance smolder(LivingEntity entity) {
        return entity.getEffect(EndReverie.DRAGON_BREATH_SMOLDER.getHolder().orElseThrow());
    }

    private static void applySmolder(LivingEntity target) {
        target.addEffect(new MobEffectInstance(
            EndReverie.DRAGON_BREATH_SMOLDER.getHolder().orElseThrow(),
            DragonBreathSmolderEffect.DURATION_TICKS, 0, false, true));
    }

    // ==================== 近战 / 格挡 / 阴燃减伤 ====================

    /** 近战命中、格挡与「龙息阴燃 -30% 使用者受伤」统一裁决。 */
    /** 返回 true 表示格挡成功并取消本次伤害。 */
    public static boolean onLivingHurt(LivingHurtEvent event) {
        if (IN_BONUS_HIT.get()) return false;
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        DamageSource source = event.getSource();
        Entity direct = source.getDirectEntity();
        Entity attackerEntity = source.getEntity();

        // 1) 携带龙息阴燃的敌人，对孪生恐惧使用者造成的伤害减少 30%
        if (victim instanceof Player vp && isHoldingTwin(vp)
            && attackerEntity instanceof LivingEntity attacker && smolder(attacker) != null) {
            event.setAmount(event.getAmount() * (1.0F - SMOLDER_DAMAGE_REDUCTION));
        }

        // 2) 下蹲持剑格挡：完全挡下来自生物的攻击，消耗 5 耐久，5 秒内不可再格挡并开启强化
        if (victim instanceof Player player && isHoldingTwin(player)
            && player.isCrouching() && attackerEntity instanceof LivingEntity attacker
            && attacker != player && !isFriendlyTo(player.getUUID(), attacker)
            && !source.is(DamageTypeTags.IS_PROJECTILE)) {
            GuardState st = GUARDS.get(player.getUUID());
            if (st == null || now >= st.cooldownUntil()) {
                ItemStack stack = player.getMainHandItem().is(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get())
                    ? player.getMainHandItem() : player.getOffhandItem();
                stack.hurtAndBreak(GUARD_DURABILITY_COST, player,
                    stack == player.getOffhandItem()
                        ? net.minecraft.world.entity.EquipmentSlot.OFFHAND
                        : net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                GUARDS.put(player.getUUID(), new GuardState(
                    now + GUARD_COOLDOWN_TICKS, now + EMPOWER_TICKS, CHOICE_NONE));
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9F, 0.8F);
                level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                    player.getX(), player.getY() + 1.2D, player.getZ(),
                    18, 0.5D, 0.6D, 0.5D, 0.02D);
                return true;
            }
        }

        // 以下仅处理玩家亲手左键近战（非弹射物、非额外伤害）
        if (!(attackerEntity instanceof Player player) || direct != player
            || source.is(DamageTypeTags.IS_PROJECTILE) || IN_BONUS_HIT.get()) return false;
        if (victim == player || isFriendlyTo(player.getUUID(), victim)) return false;

        ItemStack held = player.getMainHandItem();
        if (held.is(EndReverie.DRAGON_BREATH_SWORD.get())) {
            event.setAmount(DRAGON_SWORD_DAMAGE);
            bonusHit(level, victim, player, DRAGON_SWORD_MAGIC_DAMAGE, level.damageSources().dragonBreath());
            level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                10, 0.35D, 0.45D, 0.35D, 0.01D);
            return false;
        }

        if (held.is(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get())) {
            event.setAmount(TWIN_BASE_DAMAGE);
            applySmolder(victim);
            // 每次攻击触发两次攻击效果：第二击 10 点
            bonusHit(level, victim, player, TWIN_BASE_DAMAGE, source);
            level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                10, 0.4D, 0.5D, 0.4D, 0.015D);

            // 格挡强化互斥：先左键则锁定左键回血，先右键则锁定右键龙头
            GuardState st = GUARDS.get(player.getUUID());
            if (st != null && now < st.empowerUntil()) {
                if (st.choice() == CHOICE_NONE) {
                    GUARDS.put(player.getUUID(), new GuardState(st.cooldownUntil(), st.empowerUntil(), CHOICE_LEFT));
                    healFixed(player, GUARD_HEAL);
                } else if (st.choice() == CHOICE_LEFT) {
                    healFixed(player, GUARD_HEAL);
                }
            }
        }
        return false;
    }

    private static void healFixed(Player player, float amount) {
        player.heal(amount);
        if (player.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.HEART,
                player.getX(), player.getY() + 1.6D, player.getZ(),
                4, 0.35D, 0.2D, 0.35D, 0.01D);
        }
    }

    /** 施加一次不触发本武器主逻辑的附加伤害，并临时清零无敌时间。 */
    private static void bonusHit(ServerLevel level, LivingEntity target, Player attacker,
                                 float amount, DamageSource source) {
        if (!target.isAlive()) return;
        int prevInvuln = target.invulnerableTime;
        target.invulnerableTime = 0;
        IN_BONUS_HIT.set(true);
        try {
            target.hurtServer(level, source, amount);
        } finally {
            target.invulnerableTime = prevInvuln;
            IN_BONUS_HIT.set(false);
        }
    }

    /** 龙息阴燃不可被水或牛奶（以及任何常规清除）消除。 */
    public static boolean onEffectRemove(MobEffectEvent.Remove event) {
        return event.getEffect() == EndReverie.DRAGON_BREATH_SMOLDER.get();
    }

    // ==================== 右键：龙息弹 ====================

    /** 右键发射无抛物线、径直射向准星的龙息弹，5 秒 CD。 */
    public static boolean fireBolt(Level level, Player player, ItemStack stack) {
        if (!(level instanceof ServerLevel server)) return true;
        long now = server.getGameTime();
        Long until = BOLT_COOLDOWN.get(player.getUUID());
        if (until != null && now < until) return true;

        BOLT_COOLDOWN.put(player.getUUID(), now + BOLT_COOLDOWN_TICKS);
        player.getCooldowns().addCooldown(
            EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get().getDefaultInstance(),
            BOLT_COOLDOWN_TICKS);

        // 格挡强化互斥：先右键即锁定右键分支，之后 5 秒内左键回血不再生效
        GuardState st = GUARDS.get(player.getUUID());
        if (st != null && now < st.empowerUntil() && st.choice() == CHOICE_NONE) {
            GUARDS.put(player.getUUID(), new GuardState(st.cooldownUntil(), st.empowerUntil(), CHOICE_RIGHT));
        }

        Vec3 dir = player.getViewVector(1.0F).normalize();
        Vec3 origin = player.getEyePosition().add(dir.scale(0.85D));
        DragonBreathBoltEntity bolt = new DragonBreathBoltEntity(
            EndReverie.DRAGON_BREATH_BOLT.get(), player, server);
        bolt.setPos(origin);
        bolt.shoot(dir.x, dir.y, dir.z, (float) DragonBreathBoltEntity.STRAIGHT_SPEED, 0.0F);
        bolt.launchStraight();
        server.addFreshEntity(bolt);
        server.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.PLAYERS, 0.8F, 0.9F);
        return true;
    }

    /** 龙息弹直击敌人：额外 10 点伤害；若处于右键强化态，再唤岩浆龙头咬击 60 点。 */
    public static void onBoltDirectHit(ServerLevel level, LivingEntity target, @Nullable Entity owner) {
        if (!(owner instanceof Player player)) return;
        if (isFriendlyTo(player.getUUID(), target)) return;

        int prev = target.invulnerableTime;
        target.invulnerableTime = 0;
        try {
            IN_BONUS_HIT.set(true);
            target.hurtServer(level, level.damageSources().dragonBreath(), BOLT_DIRECT_DAMAGE);
        } finally {
            target.invulnerableTime = prev;
            IN_BONUS_HIT.set(false);
        }

        GuardState st = GUARDS.get(player.getUUID());
        if (st == null || level.getGameTime() >= st.empowerUntil()) return;
        if (st.choice() == CHOICE_NONE) {
            GUARDS.put(player.getUUID(), new GuardState(st.cooldownUntil(), st.empowerUntil(), CHOICE_RIGHT));
            spawnMagmaDragonBite(level, player, target);
        } else if (st.choice() == CHOICE_RIGHT) {
            spawnMagmaDragonBite(level, player, target);
        }
    }

    // ==================== 4×4 龙息领域 ====================

    /** 在落点升腾 10 秒的 4×4 龙息，外观与原版末影龙龙息一致，我方单位免疫。 */
    public static void spawnDragonBreathZone(ServerLevel level, Vec3 pos,
                                             @Nullable Entity owner, @Nullable LivingEntity directTarget) {
        AreaEffectCloud cloud = new AreaEffectCloud(level, pos.x, pos.y, pos.z);
        if (owner instanceof LivingEntity living) cloud.setOwner(living);
        cloud.setRadius((float) ZONE_HALF_WIDTH);
        cloud.setDuration(ZONE_DURATION_TICKS);
        cloud.setCustomParticle(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F));
        cloud.setPotionDurationScale(0.25F);
        level.addFreshEntity(cloud);
        ZONES.put(cloud.getUUID(), new ZoneState(
            cloud.getUUID(), owner == null ? null : owner.getUUID(),
            pos, level.getGameTime() + ZONE_DURATION_TICKS));
    }

    // ==================== 岩浆块龙头咬击 ====================

    /** 从目标脚下分三段钻出岩浆块组成的龙头，咬住目标造成 60 点伤害后退散。 */
    private static void spawnMagmaDragonBite(ServerLevel level, Player owner, LivingEntity target) {
        Vec3 t = target.position();
        Vec3 look = owner.getViewVector(1.0F);
        int fx = Math.abs(look.x) >= Math.abs(look.z) ? (look.x >= 0 ? 1 : -1) : 0;
        int fz = fx == 0 ? (look.z >= 0 ? 1 : -1) : 0;
        int sx = -fz, sz = fx;
        int baseY = BlockPos.containing(t).getY();

        List<BlockPos> parts = new ArrayList<>();
        // 第 0 段：颈部（自地下向上）
        for (int dy = -3; dy <= -1; dy++) {
            parts.add(new BlockPos((int) t.x, baseY + dy, (int) t.z));
        }
        // 第 1 段：头颅、双角与吻部
        parts.add(new BlockPos((int) t.x, baseY, (int) t.z));
        parts.add(new BlockPos((int) t.x + sx, baseY, (int) t.z + sz));
        parts.add(new BlockPos((int) t.x - sx, baseY, (int) t.z - sz));
        parts.add(new BlockPos((int) t.x + sx, baseY + 1, (int) t.z + sz));
        parts.add(new BlockPos((int) t.x - sx, baseY + 1, (int) t.z - sz));
        parts.add(new BlockPos((int) t.x + fx, baseY, (int) t.z + fz));
        parts.add(new BlockPos((int) t.x + fx * 2, baseY, (int) t.z + fz * 2));
        parts.add(new BlockPos((int) t.x + sx * 2 + fx, baseY + 2, (int) t.z + sz * 2 + fz));
        parts.add(new BlockPos((int) t.x - sx * 2 + fx, baseY + 2, (int) t.z - sz * 2 + fz));
        // 第 2 段：合拢的下颚
        parts.add(new BlockPos((int) t.x + fx, baseY - 1, (int) t.z + fz));
        parts.add(new BlockPos((int) t.x + fx * 2, baseY - 1, (int) t.z + fz * 2));
        parts.add(new BlockPos((int) t.x + sx, baseY - 1, (int) t.z + sz));
        parts.add(new BlockPos((int) t.x - sx, baseY - 1, (int) t.z - sz));

        Map<BlockPos, BlockState> original = new LinkedHashMap<>();
        long now = level.getGameTime();
        BITES.add(new BiteState(owner.getUUID(), target, now, original, parts, false));
        endBiteStage(level, BITES.get(BITES.size() - 1), 0);
        level.playSound(null, t.x, t.y, t.z,
            SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.PLAYERS, 1.0F, 0.6F);
    }

    /** 逐段放置岩浆块，并保存原方块状态以便退场时完整还原地形。 */
    private static void endBiteStage(ServerLevel level, BiteState bite, int stage) {
        int from = stage == 0 ? 0 : stage == 1 ? 3 : 10;
        int to = stage == 0 ? 3 : stage == 1 ? 10 : bite.parts().size();
        for (int i = from; i < to; i++) {
            BlockPos pos = bite.parts().get(i);
            if (bite.original().containsKey(pos)) continue;
            BlockState old = level.getBlockState(pos);
            if (old.is(Blocks.BEDROCK) || old.is(Blocks.END_PORTAL_FRAME)
                || old.is(Blocks.COMMAND_BLOCK) || old.is(Blocks.BARRIER)) continue;
            bite.original().put(pos, old);
            level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), 3);
        }
    }

    private static void restoreBite(ServerLevel level, BiteState bite) {
        for (Map.Entry<BlockPos, BlockState> e : bite.original().entrySet()) {
            level.setBlock(e.getKey(), e.getValue(), 3);
        }
        bite.original().clear();
    }

    // ==================== 逐 tick 驱动 ====================

    /** 服务端tick：维护龙息领域伤害/削弱、岩浆龙头动画与过期状态清理。 */
    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (event.side() != net.minecraftforge.fml.LogicalSide.SERVER) return;
        if (!(event.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();

        BOLT_COOLDOWN.entrySet().removeIf(e -> e.getValue() <= now);

        // 龙息领域：每秒（20 tick 对齐）结算一次同末影龙龙息的 6 点伤害与debuff
        if (now % 20 == 0 && !ZONES.isEmpty()) {
            List<UUID> expired = new ArrayList<>();
            for (ZoneState zone : ZONES.values()) {
                if (now >= zone.expireTick() || level.getEntity(zone.cloudId()) == null) {
                    expired.add(zone.cloudId());
                    continue;
                }
                AABB box = new AABB(
                    zone.center().x - ZONE_HALF_WIDTH, zone.center().y - 1.0D, zone.center().z - ZONE_HALF_WIDTH,
                    zone.center().x + ZONE_HALF_WIDTH, zone.center().y + 3.0D, zone.center().z + ZONE_HALF_WIDTH);
                for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box)) {
                    if (zone.ownerId() != null && isFriendlyTo(zone.ownerId(), victim)) continue;
                    if (!victim.isAlive() || victim.isInvulnerable()) continue;
                    int prev = victim.invulnerableTime;
                    victim.invulnerableTime = 0;
                    IN_BONUS_HIT.set(true);
                    try {
                        victim.hurtServer(level, level.damageSources().dragonBreath(), ZONE_DAMAGE_PER_SECOND);
                    } finally {
                        victim.invulnerableTime = prev;
                        IN_BONUS_HIT.set(false);
                    }
                    victim.addEffect(new MobEffectInstance(
                        EndReverie.DRAGON_BREATH_FIELD.getHolder().orElseThrow(),
                        25, 0, false, true));
                }
            }
            for (UUID id : expired) ZONES.remove(id);
        }

        // 免伤减弱：统一通过 LivingHurtEvent 在敌人受击时放大 20%
        for (int i = BITES.size() - 1; i >= 0; i--) {
            BiteState bite = BITES.get(i);
            long age = now - bite.startTick();
            if (age == 8) {
                endBiteStage(level, bite, 1);
            } else if (age == 14 && !bite.bitten()) {
                endBiteStage(level, bite, 2);
                LivingEntity target = bite.target();
                if (target != null && target.isAlive()
                    && !isFriendlyTo(bite.ownerId(), target)) {
                    int prev = target.invulnerableTime;
                    target.invulnerableTime = 0;
                    IN_BONUS_HIT.set(true);
                    try {
                        target.hurtServer(level, level.damageSources().magic(), BITE_DAMAGE);
                    } finally {
                        target.invulnerableTime = prev;
                        IN_BONUS_HIT.set(false);
                    }
                    level.sendParticles(ParticleTypes.FLAME,
                        target.getX(), target.getY() + 0.8D, target.getZ(),
                        32, 1.0D, 1.0D, 1.0D, 0.03D);
                    level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0F, 0.7F);
                }
                BITES.set(i, new BiteState(
                    bite.ownerId(), bite.target(), bite.startTick(),
                    bite.original(), bite.parts(), true));
            } else if (age >= BITE_TICKS) {
                restoreBite(level, bite);
                BITES.remove(i);
            }
        }
    }

    /** 处于龙息范围内的敌人，所受最终伤害额外 +20%（等效免伤效果 -20%）。 */
    public static void onZoneMitigationHurt(LivingHurtEvent event) {
        if (IN_BONUS_HIT.get()) return;
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (victim.getEffect(EndReverie.DRAGON_BREATH_FIELD.getHolder().orElseThrow()) == null) return;
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) return;
        event.setAmount(event.getAmount() * (1.0F + ZONE_DAMAGE_WEAKEN));
    }
}
