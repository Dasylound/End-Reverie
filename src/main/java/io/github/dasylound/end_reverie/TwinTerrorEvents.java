package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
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
 * <p>孪生恐惧：基础 10 点 × 每次攻击双击 + 14 点不进面板的龙息魔法伤害
 * （走 {@code end_reverie:twin_dragon_breath}，无视护甲与保护附魔，确保实吃）、
 * 3 秒龙息阴燃（4 点魔法/秒，水牛奶不可清除，
 * 携带者对我方使用者伤害 -30%）、右键 5 秒 CD 直线龙息弹 + 10 秒原版末影龙龙息云
 * （外观/扩散照搬 DragonFireball，伤害走专属 {@code end_reverie:dragon_damage}「龙族伤害」
 * 每 20 tick 6 点，无视护甲与保护、亡灵照常扣血；半径 3→7 扩张、我方免疫，
 * 另附移速 -50%、护甲与免伤 -20%、直击额外 10 点）、
 * 下蹲格挡成功消耗 5 点耐久并 5 秒无法再格挡，同时开启 5 秒左/右互斥强化：
 * 先左键则每击回 2 血；先右键则龙息弹命中后在 10×10 范围炸出一片杂乱岩浆块，
 * 伴随保留的末影龙龙吟，2 秒内快速成形又快速消散，区域内敌人先吃 60 点爆发伤害，
 * 再受两次 10 点余波伤害，我方单位完全免疫岩浆块与爆发伤害。
 */
public final class TwinTerrorEvents {

    public static final float DRAGON_SWORD_DAMAGE = 15.0F;
    public static final float DRAGON_SWORD_MAGIC_DAMAGE = 5.0F;
    public static final float TWIN_BASE_DAMAGE = 10.0F;
    /** 不写进武器面板的 14 点龙息魔法伤害：绕过护甲与保护附魔，必定实吃。 */
    public static final float TWIN_MAGIC_DAMAGE = 14.0F;
    public static final float BOLT_DIRECT_DAMAGE = 10.0F;
    /** 原版末影龙龙息伤害：每 20 tick 6 点，走专属「龙族伤害」，亡灵同样扣血。 */
    public static final float ZONE_DAMAGE_PER_SECOND = 6.0F;
    public static final float BURST_INITIAL_DAMAGE = 60.0F;
    public static final float BURST_PULSE_DAMAGE = 10.0F;
    public static final float SMOLDER_DAMAGE_REDUCTION = 0.30F;
    public static final float ZONE_DAMAGE_WEAKEN = 0.20F;
    public static final float GUARD_HEAL = 2.0F;

    public static final int BOLT_COOLDOWN_TICKS = 100;  // 5 秒
    public static final int GUARD_COOLDOWN_TICKS = 100; // 5 秒
    public static final int EMPOWER_TICKS = 100;        // 5 秒
    public static final int GUARD_DURABILITY_COST = 5;
    public static final int ZONE_DURATION_TICKS = 200;  // 10 秒
    public static final int BURST_HALF_WIDTH = 5;       // 10×10
    public static final int BURST_BLOCKS = 56;          // 杂乱散布的岩浆块数量
    public static final int BURST_TICKS = 40;           // 2 秒存续（快速成形 + 快速消散）

    private static final int CHOICE_NONE = 0;
    private static final int CHOICE_LEFT = 1;
    private static final int CHOICE_RIGHT = 2;

    /** 玩家格挡冷却 / 强化窗口 / 左右选择（互斥）。 */
    private record GuardState(long cooldownUntil, long empowerUntil, int choice) {}
    private record ZoneState(UUID cloudId, @Nullable UUID ownerId, long expireTick) {}

    /** 一次 10×10 岩浆块爆发：分三波骤起、两波余波伤害、三波速退并完整还原地形。 */
    private static final class MagmaBurst {
        final UUID ownerId;
        final Vec3 center;
        final long startTick;
        final Map<BlockPos, BlockState> original = new LinkedHashMap<>();
        final List<BlockPos> wave0 = new ArrayList<>();
        final List<BlockPos> wave1 = new ArrayList<>();
        final List<BlockPos> wave2 = new ArrayList<>();
        boolean wave1Placed;
        boolean wave2Placed;
        boolean pulse1Done;
        boolean pulse2Done;
        boolean wave0Cleared;
        boolean wave1Cleared;

        MagmaBurst(UUID ownerId, Vec3 center, long startTick) {
            this.ownerId = ownerId;
            this.center = center;
            this.startTick = startTick;
        }

        AABB area() {
            return new AABB(
                center.x - BURST_HALF_WIDTH, center.y - 2.0D, center.z - BURST_HALF_WIDTH,
                center.x + BURST_HALF_WIDTH, center.y + 4.0D, center.z + BURST_HALF_WIDTH);
        }
    }

    private static final Map<UUID, Long> BOLT_COOLDOWN = new HashMap<>();
    private static final Map<UUID, GuardState> GUARDS = new HashMap<>();
    private static final Map<UUID, ZoneState> ZONES = new LinkedHashMap<>();
    private static final List<MagmaBurst> BURSTS = new ArrayList<>();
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

    /** 判断生物是否站在「自己所属那一方」的岩浆爆发区域内。 */
    private static boolean isInFriendlyBurst(LivingEntity victim) {
        for (MagmaBurst burst : BURSTS) {
            if (isFriendlyTo(burst.ownerId, victim) && burst.area().contains(victim.position())) {
                return true;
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

        // 0) 我方单位免疫自己铺出的龙息云（龙族伤害由云直接结算，这里做事件层双保险）
        if (direct instanceof AreaEffectCloud cloud) {
            ZoneState zone = ZONES.get(cloud.getUUID());
            if (zone != null && zone.ownerId() != null && isFriendlyTo(zone.ownerId(), victim)) {
                return true;
            }
        }

        // 0b) 我方单位免疫岩浆爆发铺出的岩浆块（hot_floor 烫脚与点燃）
        if ((source.is(DamageTypeTags.BURN_FROM_STEPPING) || source.is(DamageTypeTags.IS_FIRE))
            && isInFriendlyBurst(victim)) {
            return true;
        }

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
            bonusHit(level, victim, player, DRAGON_SWORD_MAGIC_DAMAGE,
                dragonDamageSource(level, player, player));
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
            // 面板外 14 点龙息魔法伤害：无视护甲与保护附魔，不受两段近战减伤影响
            bonusHit(level, victim, player, TWIN_MAGIC_DAMAGE, twinMagicSource(level, player));
            level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                10, 0.4D, 0.5D, 0.4D, 0.015D);

            // 格挡强化互斥：先左键则锁定左键回血，先右键则锁定右键岩浆爆发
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

    /** 面板外 14 点龙息魔法伤害源：bypasses_armor + bypasses_enchantments，保护附魔挡不住。 */
    private static DamageSource twinMagicSource(ServerLevel level, Player player) {
        return new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(EndReverie.TWIN_MAGIC_DAMAGE_TYPE),
            player, player);
    }

    /**
     * 专属「龙族伤害」源（{@code end_reverie:dragon_damage}）：
     * 独立伤害属性、scaling=always、经非替换标签绕过护甲与保护附魔；
     * 显式携带直击实体与攻击者，不走原版 dragonBreath 通用源，也不经过 HARM 药水的亡灵反转。
     */
    public static DamageSource dragonDamageSource(ServerLevel level,
                                                  @Nullable Entity direct,
                                                  @Nullable Entity attacker) {
        return new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(EndReverie.DRAGON_DAMAGE_TYPE),
            direct, attacker);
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

    /** 龙息弹直击敌人：额外 10 点伤害；若处于右键强化态，再唤 10×10 岩浆块爆发。 */
    public static void onBoltDirectHit(ServerLevel level, LivingEntity target, @Nullable Entity owner) {
        if (!(owner instanceof Player player)) return;
        if (isFriendlyTo(player.getUUID(), target)) return;

        int prev = target.invulnerableTime;
        target.invulnerableTime = 0;
        try {
            IN_BONUS_HIT.set(true);
            target.hurtServer(level, dragonDamageSource(level, null, player), BOLT_DIRECT_DAMAGE);
        } finally {
            target.invulnerableTime = prev;
            IN_BONUS_HIT.set(false);
        }

        GuardState st = GUARDS.get(player.getUUID());
        if (st == null || level.getGameTime() >= st.empowerUntil()) return;
        if (st.choice() == CHOICE_NONE) {
            GUARDS.put(player.getUUID(), new GuardState(st.cooldownUntil(), st.empowerUntil(), CHOICE_RIGHT));
            spawnMagmaBurst(level, player, target);
        } else if (st.choice() == CHOICE_RIGHT) {
            spawnMagmaBurst(level, player, target);
        }
    }

    // ==================== 原版末影龙龙息云 ====================

    /**
     * 在落点生成原版末影龙龙息云（外观与扩散照搬 DragonFireball.onHit）：
     * DRAGON_BREATH 粒子、半径 3→7 原版速率扩张、potionDurationScale 0.25、持续 10 秒。
     * <p>刻意不挂原版 HARM II 效果：HARM 对亡灵（isInvertedHealAndHarm）会反转为治疗；
     * 伤害改由 onLevelTick 以专属「龙族伤害」end_reverie:dragon_damage 统一结算，
     * 无视护甲与保护附魔，亡灵照常扣血。
     */
    public static void spawnDragonBreathZone(ServerLevel level, Vec3 pos,
                                             @Nullable Entity owner, @Nullable LivingEntity directTarget) {
        AreaEffectCloud cloud = new AreaEffectCloud(level, pos.x, pos.y, pos.z);
        if (owner instanceof LivingEntity living) cloud.setOwner(living);
        cloud.setCustomParticle(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F));
        cloud.setRadius(3.0F);
        cloud.setDuration(ZONE_DURATION_TICKS);
        cloud.setWaitTime(0); // 与 ZONES 的 10 秒结算窗口严格对齐
        // 照搬原版 600 tick 涨至 7 格的扩散速率，10 秒内半径 3 → 4.33
        cloud.setRadiusPerTick((7.0F - cloud.getRadius()) / 600.0F);
        cloud.setPotionDurationScale(0.25F);
        level.addFreshEntity(cloud);
        ZONES.put(cloud.getUUID(), new ZoneState(
            cloud.getUUID(), owner == null ? null : owner.getUUID(),
            level.getGameTime() + ZONE_DURATION_TICKS));
    }

    // ==================== 10×10 杂乱岩浆块爆发（2 秒） ====================

    /**
     * 目标周围 10×10 范围骤然炸出一片杂乱岩浆块（不再是龙首造型）：
     * 起手对区域内敌人造成 60 点伤害并伴末影龙龙吟，存续 2 秒内再来两次 10 点余波；
     * 岩浆块分三波快速成形、三波快速消散并完整还原地形，我方完全免疫。
     */
    private static void spawnMagmaBurst(ServerLevel level, Player owner, LivingEntity target) {
        Vec3 t = target.position();
        BlockPos centerPos = BlockPos.containing(t);
        RandomSource rnd = level.getRandom();

        List<BlockPos> candidates = new ArrayList<>();
        for (int dx = -BURST_HALF_WIDTH; dx < BURST_HALF_WIDTH; dx++) {
            for (int dz = -BURST_HALF_WIDTH; dz < BURST_HALF_WIDTH; dz++) {
                int x = centerPos.getX() + dx;
                int z = centerPos.getZ() + dz;
                int y = findGroundY(level, x, centerPos.getY(), z, rnd);
                if (y != Integer.MIN_VALUE) candidates.add(new BlockPos(x, y, z));
            }
        }
        // Fisher-Yates 洗牌后取子集，高低错落，形成「一堆杂乱的岩浆块」而非整齐方阵
        for (int i = candidates.size() - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            BlockPos tmp = candidates.get(i);
            candidates.set(i, candidates.get(j));
            candidates.set(j, tmp);
        }
        int count = Math.min(BURST_BLOCKS, candidates.size());
        MagmaBurst burst = new MagmaBurst(owner.getUUID(), t, level.getGameTime());
        for (int i = 0; i < count; i++) {
            List<BlockPos> wave = i % 3 == 0 ? burst.wave0 : (i % 3 == 1 ? burst.wave1 : burst.wave2);
            wave.add(candidates.get(i));
        }
        BURSTS.add(burst);
        placeWave(level, burst, burst.wave0);
        applyBurstDamage(level, burst, BURST_INITIAL_DAMAGE);
        level.sendParticles(ParticleTypes.FLAME,
            t.x, t.y + 0.8D, t.z, 48, 4.5D, 1.5D, 4.5D, 0.05D);
        level.playSound(null, t.x, t.y, t.z,
            SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.PLAYERS, 1.0F, 0.6F);
        // 保留用户认可的龙吟声：末影龙咆哮
        level.playSound(null, t.x, t.y, t.z,
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0F, 0.7F);
    }

    /** 在目标附近上下 2~3 格找可安全替换的实心地面，并随机抬高 0~1 格制造参差感。 */
    private static int findGroundY(ServerLevel level, int x, int centerY, int z, RandomSource rnd) {
        for (int dy = 2; dy >= -3; dy--) {
            BlockState st = level.getBlockState(new BlockPos(x, centerY + dy, z));
            if (st.isAir() || st.is(Blocks.LAVA) || st.is(Blocks.WATER)) continue;
            if (st.isSolid()) {
                if (st.hasBlockEntity() || st.is(Blocks.BEDROCK) || st.is(Blocks.BARRIER)
                    || st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.COMMAND_BLOCK)) {
                    return Integer.MIN_VALUE;
                }
                return centerY + dy + (rnd.nextFloat() < 0.38F ? 1 : 0);
            }
        }
        return Integer.MIN_VALUE;
    }

    /** 放置一波岩浆块，并保存原方块状态以便退场时完整还原地形。 */
    private static void placeWave(ServerLevel level, MagmaBurst burst, List<BlockPos> wave) {
        for (BlockPos pos : wave) {
            if (burst.original.containsKey(pos)) continue;
            BlockState old = level.getBlockState(pos);
            if (old.hasBlockEntity() || old.is(Blocks.BEDROCK) || old.is(Blocks.END_PORTAL_FRAME)
                || old.is(Blocks.COMMAND_BLOCK) || old.is(Blocks.BARRIER)) continue;
            burst.original.put(pos, old);
            level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), 3);
        }
    }

    /** 快速消散一波岩浆块，还原那一波的原方块。 */
    private static void clearWave(ServerLevel level, MagmaBurst burst, List<BlockPos> wave) {
        for (BlockPos pos : wave) {
            BlockState old = burst.original.get(pos);
            if (old != null) level.setBlock(pos, old, 3);
        }
    }

    /** 对 10×10 区域内所有非我方生物结算一次爆发伤害，并迸出火焰粒子。 */
    private static void applyBurstDamage(ServerLevel level, MagmaBurst burst, float amount) {
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, burst.area())) {
            if (!victim.isAlive() || victim.isInvulnerable()) continue;
            if (isFriendlyTo(burst.ownerId, victim)) continue;
            int prev = victim.invulnerableTime;
            victim.invulnerableTime = 0;
            IN_BONUS_HIT.set(true);
            try {
                victim.hurtServer(level, level.damageSources().magic(), amount);
            } finally {
                victim.invulnerableTime = prev;
                IN_BONUS_HIT.set(false);
            }
            level.sendParticles(ParticleTypes.FLAME,
                victim.getX(), victim.getY() + 0.8D, victim.getZ(),
                14, 0.7D, 0.9D, 0.7D, 0.02D);
        }
    }

    // ==================== 逐 tick 驱动 ====================

    /** 服务端tick：维护龙息领域伤害/削弱、10×10 岩浆块爆发与过期状态清理。 */
    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (event.side() != net.minecraftforge.fml.LogicalSide.SERVER) return;
        if (!(event.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();

        BOLT_COOLDOWN.entrySet().removeIf(e -> e.getValue() <= now);

        // 龙息领域：每 20 tick 以专属「龙族伤害」结算 6 点（无视护甲/保护，亡灵同样扣血），并维持减速/破甲 debuff
        if (!ZONES.isEmpty()) {
            List<UUID> expired = new ArrayList<>();
            for (ZoneState zone : ZONES.values()) {
                if (now >= zone.expireTick()
                    || !(level.getEntity(zone.cloudId()) instanceof AreaEffectCloud cloud)) {
                    expired.add(zone.cloudId());
                    continue;
                }
                if (now % 20 != 0) continue;
                float r = cloud.getRadius();
                AABB box = new AABB(
                    cloud.getX() - r, cloud.getY() - 1.0D, cloud.getZ() - r,
                    cloud.getX() + r, cloud.getY() + 3.0D, cloud.getZ() + r);
                for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box)) {
                    if (zone.ownerId() != null && isFriendlyTo(zone.ownerId(), victim)) continue;
                    if (!victim.isAlive() || victim.isInvulnerable()) continue;
                    double dx = victim.getX() - cloud.getX();
                    double dz = victim.getZ() - cloud.getZ();
                    if (dx * dx + dz * dz > r * r) continue;
                    Entity ownerEntity = zone.ownerId() == null ? null : level.getEntity(zone.ownerId());
                    int prev = victim.invulnerableTime;
                    victim.invulnerableTime = 0;
                    IN_BONUS_HIT.set(true);
                    try {
                        victim.hurtServer(level, dragonDamageSource(level, cloud, ownerEntity),
                            ZONE_DAMAGE_PER_SECOND);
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

        // 10×10 岩浆块爆发：0.25s / 0.5s 续成形，0.7s / 1.4s 各一次 10 点余波，
        // 1.6s / 1.8s / 2.0s 三波速退；我方在区域内始终熄灭余火
        for (int i = BURSTS.size() - 1; i >= 0; i--) {
            MagmaBurst burst = BURSTS.get(i);
            long age = now - burst.startTick;
            if (!burst.wave1Placed && age >= 5) {
                placeWave(level, burst, burst.wave1);
                burst.wave1Placed = true;
            }
            if (!burst.wave2Placed && age >= 10) {
                placeWave(level, burst, burst.wave2);
                burst.wave2Placed = true;
            }
            if (!burst.pulse1Done && age >= 14) {
                applyBurstDamage(level, burst, BURST_PULSE_DAMAGE);
                burst.pulse1Done = true;
            }
            if (!burst.pulse2Done && age >= 28) {
                applyBurstDamage(level, burst, BURST_PULSE_DAMAGE);
                burst.pulse2Done = true;
            }
            if (!burst.wave0Cleared && age >= 32) {
                clearWave(level, burst, burst.wave0);
                burst.wave0Cleared = true;
            }
            if (!burst.wave1Cleared && age >= 36) {
                clearWave(level, burst, burst.wave1);
                burst.wave1Cleared = true;
            }
            if (age >= BURST_TICKS) {
                for (Map.Entry<BlockPos, BlockState> e : burst.original.entrySet()) {
                    level.setBlock(e.getKey(), e.getValue(), 3);
                }
                burst.original.clear();
                BURSTS.remove(i);
                continue;
            }
            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, burst.area())) {
                if (isFriendlyTo(burst.ownerId, living)) living.setRemainingFireTicks(0);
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
