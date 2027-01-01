package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 龙息剑 / 龙息鳞刃·孪生恐惧 全部战斗机制：
 *
 * <p>龙息剑：15 点近战 + 5 点龙息魔法伤害，耐久 1200。
 * <p>孪生恐惧：基础 10 点 × 每次攻击双击 + 14 点不进面板的龙息魔法伤害
 * （走 {@code end_reverie:twin_dragon_breath}，无视护甲与保护附魔，确保实吃）、
 * 3 秒龙息阴燃（4 点魔法/秒，水牛奶不可清除，
 * 携带者对我方使用者伤害 -30%）、右键长按持续喷出 20 格龙息波（参考终焉末地权杖的光束：
 * 从眼前沿准星连续倾泻，密集 DRAGON_BREATH 粒子铺满整条波，扫中的生物吃龙息直击并向外推，
 * 但不吸附锁定；松开右键即收束并在终点炸成 10 秒原版末影龙龙息云，冷却从波结束时开始计时 5 秒）；
 * 云形态外观/扩散照搬 DragonFireball，云载瞬间效果由原版 AreaEffectCloud 每 20 tick 原生结算
 * 专属 {@code end_reverie:dragon_damage}「龙族伤害」6 点，无视护甲与保护、亡灵照常扣血，
 * 非龙族生物 1.5 倍；半径 3→7 扩张、我方免疫，另附移速 -50%、护甲与免伤 -20%、
 * 直击额外 10 点）、
 * 下蹲格挡成功消耗 5 点耐久并 5 秒无法再格挡，同时开启 5 秒左/右互斥强化：
 * 先左键则每击回 2 血；先右键则龙息波命中后在 10×10 范围炸出一片杂乱岩浆块，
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
    /** 龙族伤害对非龙族生物（不在 #end_reverie:dragon 内）的倍率。 */
    public static final float DRAGON_NON_DRAGON_MULTIPLIER = 1.5F;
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

    /** 龙息波最大射程（格）：与终焉末地权杖的能量波一致。 */
    public static final double WAVE_RANGE = 20.0D;
    /** 波身半径（格）：波柱沿线两侧这个范围内的敌人都会被击中并外推；粒子也收束在这个半径内。 */
    public static final double WAVE_HALF_WIDTH = 0.5D;
    /** 视觉起点（孪生恐惧剑锋）相对眼睛的偏移：向前 / 向右 / 向下（格）。 */
    private static final double BLADE_TIP_FORWARD = 1.0D;
    private static final double BLADE_TIP_RIGHT = 0.34D;
    private static final double BLADE_TIP_DOWN = 0.42D;
    /** 外推速度（格/刻）：参考权杖能量波的外推力度，但不吸附锁定。 */
    public static final double WAVE_PUSH_SPEED = 0.95D;
    /** 持续引导时，已命中目标每秒再吃的龙息伤害（龙族伤害基础值，非龙族 1.5 倍）。 */
    public static final float WAVE_DAMAGE_PER_SECOND = 6.0F;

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

    private static final Map<UUID, GuardState> GUARDS = new HashMap<>();
    private static final Map<UUID, ZoneState> ZONES = new LinkedHashMap<>();
    private static final List<MagmaBurst> BURSTS = new ArrayList<>();

    /**
     * 一道正在持续引导的龙息波（右键长按期间常驻）：
     * 记录使用者、当前视觉/判定用的光束几何，以及已经直击过 / 下次持续伤害结算刻的目标。
     * 只沿波向外推，绝不吸附锁定或改变重力。
     */
    private static final class BreathChannel {
        final UUID ownerId;
        final long startTick;
        final Set<UUID> touched = new HashSet<>();
        final Map<UUID, Long> nextTickDamage = new HashMap<>();
        Vec3 origin = Vec3.ZERO;
        Vec3 dir = new Vec3(0.0D, 0.0D, 1.0D);
        double maxDistance = WAVE_RANGE;
        /** 粒子显示用的剑锋起点与末端（末端与准星命中点 / 射程尽头一致）。 */
        Vec3 visualOrigin = Vec3.ZERO;
        Vec3 visualEnd = Vec3.ZERO;

        BreathChannel(UUID ownerId, long startTick) {
            this.ownerId = ownerId;
            this.startTick = startTick;
        }

        Vec3 pointAt(double distance) {
            return origin.add(dir.scale(distance));
        }

        /** 粒子显示位置：从剑锋起点沿直线过渡到落点末端（distance 为沿波的距离）。 */
        Vec3 visualPointAt(double distance) {
            double t = maxDistance <= 1.0E-4D ? 0.0D : Math.max(0.0D, Math.min(1.0D, distance / maxDistance));
            return visualOrigin.add(visualEnd.subtract(visualOrigin).scale(t));
        }
    }

    /** 玩家 UUID -> 正在引导的龙息波。 */
    private static final Map<UUID, BreathChannel> CHANNELS = new HashMap<>();
    /** 防止额外双击 / 龙息附伤递归触发本监听器。 */
    private static final ThreadLocal<Boolean> IN_BONUS_HIT = ThreadLocal.withInitial(() -> false);

    private TwinTerrorEvents() {}

    // ==================== 友军判定 ====================

    /**
     * 我方单位：使用者本人、其末影仆从 / 狂暴仆从、缔结契约的吸血鬼及召唤物，
     * 以及 /stop @ 标记为友方的玩家。龙息领域与龙息波均不伤害他们。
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

        // 0) 我方单位免疫自己铺出的龙息云（龙族伤害由云原生效力结算，这里是事件层双保险）
        if (direct instanceof AreaEffectCloud cloud) {
            ZoneState zone = ZONES.get(cloud.getUUID());
            if (zone != null && zone.ownerId() != null && isFriendlyTo(zone.ownerId(), victim)) {
                return true;
            }
        }
        // 龙族伤害不是近战或弹射物，不参与下蹲格挡与阴燃减伤判定
        if (source.is(EndReverie.DRAGON_DAMAGE_TYPE)) return false;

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
            bonusHit(level, victim, player, dragonDamageFor(victim, DRAGON_SWORD_MAGIC_DAMAGE),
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

    /** 是否属于龙族（#end_reverie:dragon：末影龙、海龙欧格娜）。 */
    public static boolean isDragon(LivingEntity entity) {
        return entity.getType().is(EndReverie.DRAGON_TYPE_TAG);
    }

    /** 龙族伤害对龙族原值、对非龙族生物（羊、僵尸、玩家等）直接 1.5 倍。 */
    public static float dragonDamageFor(LivingEntity target, float base) {
        return isDragon(target) ? base : base * DRAGON_NON_DRAGON_MULTIPLIER;
    }

    /** 云载伤害的友军免疫：由云 UUID 反查所属龙息区，我方单位完全不扣血。 */
    public static boolean isFriendlyCloud(@Nullable Entity cloud, LivingEntity victim) {
        if (!(cloud instanceof AreaEffectCloud aec)) return false;
        ZoneState zone = ZONES.get(aec.getUUID());
        return zone != null && zone.ownerId() != null && isFriendlyTo(zone.ownerId(), victim);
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

    // ==================== 右键长按：持续龙息波 ====================

    /**
     * 开始引导龙息波（右键按下时由武器调用）。引导期间每 tick 持续从孪生恐惧剑锋处沿准星喷出 20 格龙息光束：
     * 参考终焉末地权杖能量波的释放方式，密集 DRAGON_BREATH 粒子铺满整条波；
     * 扫中的生物吃龙息直击（及强化态岩浆爆发）并沿波向外推，但不吸附、不锁定、不吸掉落物；
     * 松开右键（或切换物品/死亡）时收束并在终点炸成 10 秒原版末影龙龙息云，
     * 冷却从这一刻（波结束）开始计时 5 秒。
     */
    public static boolean beginBreathChannel(Level level, Player player) {
        if (!(level instanceof ServerLevel server)) return true;
        if (!player.isAlive()) return false;
        UUID id = player.getUUID();
        if (CHANNELS.containsKey(id)) return true;
        long now = server.getGameTime();
        // 格挡强化互斥：先右键即锁定右键分支，之后 5 秒内左键回血不再生效
        GuardState st = GUARDS.get(id);
        if (st != null && now < st.empowerUntil() && st.choice() == CHOICE_NONE) {
            GUARDS.put(id, new GuardState(st.cooldownUntil(), st.empowerUntil(), CHOICE_RIGHT));
        }
        BreathChannel channel = new BreathChannel(id, now);
        updateChannelGeometry(channel, player);
        CHANNELS.put(id, channel);
        server.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.PLAYERS, 0.85F, 0.9F);
        PowerParticleOption option = PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F);
        server.sendParticles(option, channel.visualOrigin.x, channel.visualOrigin.y, channel.visualOrigin.z,
            20, 0.12D, 0.12D, 0.12D, 0.02D);
        return true;
    }

    /** 每 tick 驱动所有正在引导的龙息波：校验长按状态、刷新几何、铺密集粒子、结算外推与伤害。 */
    private static void tickBreathChannels(ServerLevel level) {
        if (CHANNELS.isEmpty()) return;
        long now = level.getGameTime();
        for (BreathChannel channel : new ArrayList<>(CHANNELS.values())) {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(channel.ownerId);
            if (owner == null) {
                CHANNELS.remove(channel.ownerId);
                continue;
            }
            // 只由持有者所在维度处理；别的维度 tick 不碰这道波
            if (owner.level() != level) continue;
            boolean channeling = owner.isAlive() && !owner.isSpectator() && owner.isUsingItem()
                && owner.getUseItem().is(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get());
            if (!channeling) {
                endBreathChannel(level, channel, owner);
                continue;
            }
            updateChannelGeometry(channel, owner);
            emitChannelParticles(level, channel, now);
            applyChannelEffects(level, channel, owner, now);
        }
    }

    /**
     * 刷新光束几何：判定/目标射线从眼前 0.85 格沿当前视线延伸到准星命中的实体/方块或 20 格尽头；
     * 粒子显示则从右手孪生恐惧的剑锋处起手（视线右下方，不挡第一人称准星），一路收敛到准星落点。
     */
    private static void updateChannelGeometry(BreathChannel channel, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getViewVector(1.0F).normalize();
        double maxDistance = WAVE_RANGE;
        HitResult hit = player.pick(WAVE_RANGE + 0.85D, 1.0F, false);
        if (hit.getType() != HitResult.Type.MISS) {
            maxDistance = Math.max(0.6D, eye.distanceTo(hit.getLocation()) - 0.85D);
        }
        channel.dir = dir;
        channel.origin = eye.add(dir.scale(0.85D));
        channel.maxDistance = maxDistance;
        channel.visualEnd = channel.origin.add(dir.scale(maxDistance));
        // 右手持剑：以视线水平右向量 + 世界向下定出剑锋位置
        Vec3 right = new Vec3(-1.0D, 0.0D, 0.0D);
        double flatLen = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        if (flatLen > 1.0E-4D) {
            right = new Vec3(-dir.z / flatLen, 0.0D, dir.x / flatLen);
        }
        channel.visualOrigin = eye
            .add(dir.scale(BLADE_TIP_FORWARD))
            .add(right.scale(BLADE_TIP_RIGHT))
            .add(0.0D, -BLADE_TIP_DOWN, 0.0D);
    }

    /** 沿整条波身每 tick 持续铺 DRAGON_BREATH 粒子：自剑锋起手、收束在 0.5 格半径内，不描宽轮廓。 */
    private static void emitChannelParticles(ServerLevel level, BreathChannel channel, long now) {
        PowerParticleOption option = PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F);
        double len = channel.maxDistance;
        // 整条波身：每 1 格 5 粒，抖动收在 0.5 格半径内，形成一道细而实的龙息束
        for (double d = 0.0D; d < len; d += 1.0D) {
            Vec3 p = channel.visualPointAt(d + 0.5D);
            level.sendParticles(option, p.x, p.y, p.z, 5, 0.16D, 0.16D, 0.16D, 0.01D);
        }
        // 波头（准星落点）：略浓一簇
        Vec3 tip = channel.visualPointAt(len);
        level.sendParticles(option, tip.x, tip.y, tip.z, 16, 0.2D, 0.2D, 0.2D, 0.02D);
        // 剑锋喷口：从剑锋处涌出的一小簇
        Vec3 start = channel.visualOrigin;
        level.sendParticles(option, start.x, start.y, start.z, 8, 0.1D, 0.1D, 0.1D, 0.02D);
    }

    /** 波柱内所有敌方生物：首次触及立即直击，其后每秒续伤；全程沿波向外推（不吸附）。 */
    private static void applyChannelEffects(ServerLevel level, BreathChannel channel,
                                            ServerPlayer owner, long now) {
        Vec3 p0 = channel.origin;
        Vec3 p1 = channel.pointAt(channel.maxDistance);
        double inflate = WAVE_HALF_WIDTH + 2.0D;
        AABB area = new AABB(
            Math.min(p0.x, p1.x) - inflate, Math.min(p0.y, p1.y) - inflate, Math.min(p0.z, p1.z) - inflate,
            Math.max(p0.x, p1.x) + inflate, Math.max(p0.y, p1.y) + inflate, Math.max(p0.z, p1.z) + inflate);
        PowerParticleOption option = PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (living == owner || !living.isAlive() || living.isSpectator()) continue;
            if (isFriendlyTo(channel.ownerId, living)) continue;
            Vec3 center = living.getBoundingBox().getCenter();
            Vec3 rel = center.subtract(channel.origin);
            double along = rel.dot(channel.dir);
            if (along < 0.3D || along > channel.maxDistance + 0.6D) continue;
            Vec3 closest = channel.origin.add(channel.dir.scale(along));
            double lateral = closest.distanceTo(center);
            if (lateral > WAVE_HALF_WIDTH + living.getBbWidth() * 0.5D) continue;
            // 波不穿墙：中间被实心方块挡住的目标不吃波
            if (!owner.hasLineOfSight(living)) continue;

            boolean first = channel.touched.add(living.getUUID());
            if (first) {
                onBoltDirectHit(level, living, owner);
                channel.nextTickDamage.put(living.getUUID(), now + 20L);
                level.sendParticles(option, center.x, center.y, center.z,
                    26, 0.45D, 0.6D, 0.45D, 0.02D);
            } else if (now >= channel.nextTickDamage.getOrDefault(living.getUUID(), now + 20L)) {
                damageDragon(level, living, owner, WAVE_DAMAGE_PER_SECOND);
                channel.nextTickDamage.put(living.getUUID(), now + 20L);
                level.sendParticles(option, center.x, center.y, center.z,
                    12, 0.35D, 0.5D, 0.35D, 0.02D);
            }
            // 只沿波向朝外推（参考权杖能量波的外推，但不吸附、不锁定、不改重力）
            living.setDeltaMovement(channel.dir.scale(WAVE_PUSH_SPEED).add(0.0D, 0.10D, 0.0D));
            living.hurtMarked = true;
        }
    }

    /** 波结束（松开右键/切换物品/死亡）：在终点生成 10 秒原版末影龙龙息云，并从此刻起算 5 秒冷却。 */
    private static void endBreathChannel(ServerLevel level, BreathChannel channel, @Nullable Player owner) {
        CHANNELS.remove(channel.ownerId);
        Vec3 pos = channel.pointAt(channel.maxDistance);
        spawnDragonBreathZone(level, pos, owner, null);
        level.playSound(null, pos.x, pos.y, pos.z,
            SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.PLAYERS, 0.9F, 0.9F);
        level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
            pos.x, pos.y, pos.z, 56, 1.5D, 0.7D, 1.5D, 0.03D);
        if (owner != null) {
            owner.getCooldowns().addCooldown(
                new ItemStack(EndReverie.DRAGON_BREATH_SCALE_BLADE_TWIN_TERROR.get()), BOLT_COOLDOWN_TICKS);
        }
    }

    /** 龙息波首次触及敌人：直击 10 点龙族伤害；若处于右键强化态，再唤 10×10 岩浆块爆发。 */
    public static void onBoltDirectHit(ServerLevel level, LivingEntity target, @Nullable Entity owner) {
        if (!(owner instanceof Player player)) return;
        if (isFriendlyTo(player.getUUID(), target)) return;

        damageDragon(level, target, player, BOLT_DIRECT_DAMAGE);

        GuardState st = GUARDS.get(player.getUUID());
        if (st == null || level.getGameTime() >= st.empowerUntil()) return;
        if (st.choice() == CHOICE_NONE) {
            GUARDS.put(player.getUUID(), new GuardState(st.cooldownUntil(), st.empowerUntil(), CHOICE_RIGHT));
            spawnMagmaBurst(level, player, target);
        } else if (st.choice() == CHOICE_RIGHT) {
            spawnMagmaBurst(level, player, target);
        }
    }

    /**
     * 结算一次龙族伤害：临时清零无敌帧后走专属「龙族伤害」源（无视护甲与保护附魔、非龙族 1.5 倍）。
     * 双保险：若事件链因外部原因未实际扣血（例如被拦截/返回失败），立即改用通用魔法伤害补足同等数值，
     * 确保被龙息波扫中的生物必定掉血。
     */
    private static void damageDragon(ServerLevel level, LivingEntity target, Player attacker, float base) {
        if (!target.isAlive()) return;
        float amount = dragonDamageFor(target, base);
        int prev = target.invulnerableTime;
        target.invulnerableTime = 0;
        IN_BONUS_HIT.set(true);
        try {
            float before = target.getHealth();
            boolean hurt = target.hurtServer(level, dragonDamageSource(level, attacker, attacker), amount);
            if (!hurt || (target.isAlive() && target.getHealth() >= before - 1.0E-3F)) {
                target.invulnerableTime = 0;
                target.hurtServer(level, level.damageSources().magic(), amount);
            }
        } finally {
            target.invulnerableTime = prev;
            IN_BONUS_HIT.set(false);
        }
    }

    // ==================== 原版末影龙龙息云 ====================

    /**
     * 在落点生成原版末影龙龙息云（外观与扩散照搬 DragonFireball.onHit）：
     * DRAGON_BREATH 粒子、半径 3→7 原版速率扩张、potionDurationScale 0.25、持续 10 秒。
     * <p>刻意不挂原版 HARM II 效果：HARM 对亡灵（isInvertedHealAndHarm）会反转为治疗；
     * 改挂 {@code end_reverie:dragon_breath_damage} 云载瞬间效果，
     * 由原版 AreaEffectCloud 每 20 tick 原生以专属「龙族伤害」结算，
     * 无视护甲与保护附魔，亡灵照常扣血，非龙族再吃 1.5 倍。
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
        // 与 0.4.6 已验证有效的原版 HARM II 云完全同构，只是换成专属「龙族伤害」瞬间效果
        cloud.addEffect(new MobEffectInstance(
            EndReverie.DRAGON_BREATH_DAMAGE.getHolder().orElseThrow(), 1, 0));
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

        // 龙息波：长按引导期间持续铺粒子、外推并结算伤害，松开后收束成云并从波结束起算冷却
        tickBreathChannels(level);

        // 龙息领域：伤害与减速/破甲 debuff 全交原版 AreaEffectCloud 的云载瞬间效果原生结算，
        // 这里只维护我方友军免疫所需的 ZONES 过期清理，绝不再手动补刀造成双份或空转
        if (!ZONES.isEmpty()) {
            List<UUID> expired = new ArrayList<>();
            for (ZoneState zone : ZONES.values()) {
                if (now >= zone.expireTick() || level.getEntity(zone.cloudId()) == null) {
                    expired.add(zone.cloudId());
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
