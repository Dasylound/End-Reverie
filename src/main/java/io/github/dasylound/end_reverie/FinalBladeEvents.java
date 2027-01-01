package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.FinalOchreThunderBladeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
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
 * 龙炎·终末赭霆裁世 全部战斗机制（服务端权威）：
 *
 * <p><b>左键</b>：面板 15 点；每次命中 50/50 降下一道不伤自身/不引燃方块的落雷
 * （12 点 {@code end_reverie:electric}）或挂 3 秒「终末龙息灼烧」（每秒 3 点龙族伤害、不吃 1.5 倍）；
 * 复活后 30 秒内两者同时触发。
 * <p><b>下蹲格挡</b>：仅挡有明确攻击者的近战/投射物，完全免伤；攻击者吃 2 秒「龙刃和鸣」
 * （禁操作 + ARMOR ×0.9）；成功后全技能冷却 5 秒。
 * <p><b>右键</b>：双手持剑躬身前劈，沿玩家当前面朝方向、身前 2 格起循序渐进「拔地而起」
 * 出左前 / 正前 / 右前 三列彼此分离的岩浆地刺——首段各仅一格方块且三列靠拢，随后横向
 * 偏移一路张开成扇形（末端三列相隔 24 格）、逐段升高到底座菱形锥刺（最高 15 格），
 * 总长 20 格（身前 2..21 格），每 2 tick 向前推进一段，每段破土都带碎屑喷涌、烟尘、
 * 电光与低沉破土地鸣；冷却 5 秒，期间左键附带火焰附加 II。
 * <p><b>复活连招·腰斩爆破</b>：拒死回归后右键放刺，再由专用网络包在左键按下时请求服务端
 * 化为向前方大范围斩击（即使挥空也生效），横斩眼前整条 20 格地刺；腰斩后按「先展开 → 再上飘 → 后爆炸」
 * 分三段演出：前 2 tick 横斩弧光由中心向两翼展开（此时被斩断的上半截悬停在原位），
 * 随后 8 tick 上半截化作约 586 格可见浮空岩浆块缓慢上飘（只取每列上部约 35%，数量适中不遮视野），
 * 满 0.5 秒时爆炸——上半截浮空块与下半截地刺在同一 tick 一起消失，不留任何掉落物或残留实体，
 * 对面前 ±48°、半径 26 格内敌人造成 50 点龙族伤害（若释放者处于死亡复活状态再 +15 点，共 65 点）
 * 与三列同步粒子，绝不破坏周围方块。
 * 该一刀斩碎已改为常驻：右键放出地刺后任意时刻左键都能触发，不再限定复活连招窗口。
 * <p><b>终焉之刻·拒死回归</b>：血量归零引爆一颗绑定终焉龙晶（完整终焉龙晶大爆炸 +
 * 紫色粒子加倍 + 洪亮回荡钟声），玩家免爆炸伤害并回 50% 最大生命，2 秒绝对无敌，
 * 获得 3 分钟 10 点黄血 / 力量 III / 抗性 I、30 秒生命恢复、30 秒左键必双触发；
 * 每爆一颗损一半耐久，两颗耗尽变破损的裁世之刃。
 * <p><b>主场优势</b>：主手持刀时半径 50 格内哭泣的黑曜石 → 10% 免伤、黑曜石 → 1.5× 主动伤害、
 * 末地石 → 技能冷却减半，三项独立叠加。
 */
public final class FinalBladeEvents {

    public static final String LIGHTNING_TAG = "end_reverie_final_blade_lightning";

    public static final float BASE_DAMAGE = 15.0F;
    public static final float LIGHTNING_DAMAGE = 12.0F;
    public static final float SLASH_DAMAGE = 50.0F;          // 腰斩爆破基础伤害（原 40 点 +10）
    public static final float REVIVE_CLEAVE_BONUS = 15.0F;  // 处于拒死回归复活状态时腰斩爆破额外 +15
    public static final int SKILL_COOLDOWN_TICKS = 100;      // 5 秒
    public static final int REVIVE_DOUBLE_TICKS = 600;       // 30 秒
    public static final int REVIVE_BUFF_TICKS = 3600;        // 3 分钟
    public static final int REVIVE_REGEN_TICKS = 600;        // 30 秒
    public static final float REVIVE_HEALTH_FRACTION = 0.5F;
    public static final float REVIVE_ABSORPTION = 10.0F;
    public static final float HOME_DAMAGE_REDUCTION = 0.10F;
    public static final float HOME_DAMAGE_MULTIPLIER = 1.5F;
    public static final double HOME_RADIUS = 50.0D;
    public static final int SPIKE_DURATION_TICKS = 60;       // 长满后自然存在 3 秒
    public static final int SPIKE_START_DISTANCE = 2;        // 身前 2 格起
    public static final int SPIKE_STEPS = 20;                // 总长 20 格（2..21 格）
    public static final int SPIKE_TIP_DISTANCE = SPIKE_START_DISTANCE + SPIKE_STEPS - 1; // 21
    public static final int SPIKE_GROW_TICKS = 2;            // 每 2 tick 向前长出一段
    /** 每段锥刺中心高度：第一段只有 1 格方块，越往前方块越多、最高 15 格。 */
    public static final int[] SPIKE_HEIGHT_BY_STEP = {1, 1, 2, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 12, 13, 13, 14, 15, 15};
    /** 每段左/右两列相对中列的横向偏移：起步只隔 2 格，越往前三列呈扇形大幅张开到 12 格。 */
    public static final int[] SPIKE_LATERAL_BY_STEP = {2, 2, 2, 3, 3, 4, 5, 5, 6, 7, 7, 8, 9, 10, 10, 11, 11, 12, 12, 12};
    /** 每段锥刺底座半径：起步是单格石针，随后 3×3 削角成十字菱形锥刺。 */
    public static final int[] SPIKE_RADIUS_BY_STEP = {0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1};
    public static final int SPIKE_MAX_HEIGHT = 15;
    public static final double SPIKE_SECTOR_RADIUS = 26.0D; // 覆盖整条 20 格地刺与末端外沿一圈
    public static final float SPIKE_CONTACT_DAMAGE = 8.0F;  // 站在地刺上/紧贴地刺每 0.5 秒受到的龙族伤害
    public static final int SPIKE_HIT_INTERVAL_TICKS = 10;
    public static final double SPIKE_CLEAVE_RADIUS = 26.0D;  // 覆盖整条 20 格地刺 + 底座
    public static final double SPIKE_SECTOR_COS = Math.cos(Math.toRadians(48.0D));
    public static final int CLEAVE_FUSE_TICKS = 10;          // 腰斩后满 0.5 秒爆炸
    public static final int CLEAVE_UNFOLD_TICKS = 2;         // 前 2 tick：横斩弧光由中心向两翼展开（方块悬停）
    public static final double CLEAVE_CUT_FRACTION = 0.65D;  // 每列保留下部 65%，上部约 35%（≈586 格）化浮空飘起
    private static final String FLOATER_TAG_PREFIX = "end_reverie_float_at:"; // 兜底过期清理标记
    public static final int REVIVE_INVULN_TICKS = 40;        // 复活后 2 秒绝对无敌
    public static final float FIRE_ASPECT_II_DAMAGE = 2.0F;
    public static final int FIRE_ASPECT_II_TICKS = 80;       // 4 秒
    public static final int FIRE_BLADE_WINDOW_TICKS = 100;   // 右键技能后火焰附加仅持续 5 秒（非永驻）

    /** 龙晶 / 灼烧归属 / 免伤窗口等按 tick 计时的状态。 */
    private record OwnerUntil(UUID owner, long expireTick) {}
    private record HomeState(boolean weepingObsidian, boolean obsidian, boolean endStone) {}

    /** 一次三向循序渐进岩浆地刺：逐段生长、可被腰斩、只还原自身方块。 */
    private static final class MagmaSpike {
        final UUID ownerId;
        final long startTick;
        final long expireTick;
        final net.minecraft.resources.ResourceKey<Level> dimension;
        final Vec3 origin;
        final Vec3 forward;
        final float yaw;
        final boolean reviveChain;
        int grownSteps = 0;
        long detonateTick = -1L;                             // >=0 表示已被腰斩，等待爆炸
        long cleaveTick = -1L;                               // 腰斩起始 tick（展开→上飘→爆炸的时间轴基准）
        boolean riseStarted = false;                         // 浮空块是否已开始上飘
        final Map<BlockPos, BlockState> original = new LinkedHashMap<>();
        final List<BlockPos> placed = new ArrayList<>();
        /** 被斩断各列的上半截起点（用于 0.5 秒融合阶段的点缀火星粒子）。 */
        final List<Vec3> riseSources = new ArrayList<>();
        /** 被斩飞的上半截：关闭重力/碰撞的浮空岩浆块实体，先悬停、展开后上飘，爆炸时与下半截一起消失。 */
        final List<net.minecraft.world.entity.item.FallingBlockEntity> floaters = new ArrayList<>();
        /** 与 floaters 一一对应的上飘初速度，展开阶段结束后才真正施加。 */
        final List<Vec3> floaterRiseVel = new ArrayList<>();
        /** 地刺危险列：key=(x,0,z)，value={最低Y, 最高Y}，用于整圈伤害判定。 */
        final Map<Long, int[]> columns = new HashMap<>();

        MagmaSpike(UUID ownerId, long startTick, net.minecraft.resources.ResourceKey<Level> dimension,
                   Vec3 origin, Vec3 forward, float yaw, boolean reviveChain) {
            this.ownerId = ownerId;
            this.startTick = startTick;
            this.dimension = dimension;
            // 长满后再保持 3 秒
            this.expireTick = startTick + SPIKE_STEPS * SPIKE_GROW_TICKS + SPIKE_DURATION_TICKS;
            this.origin = origin;
            this.forward = forward;
            this.yaw = yaw;
            this.reviveChain = reviveChain;
        }
    }

    private static final Map<UUID, Long> SKILL_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> REVIVE_DOUBLE = new HashMap<>();
    /** 处于「拒死回归」复活状态（与复活增益同为 3 分钟），期间腰斩爆破额外 +15 伤害。 */
    private static final Map<UUID, Long> REVIVED_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> REVIVE_INVULN = new HashMap<>();
    private static final Map<UUID, Long> REVIVE_ABSORPTION_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> BLAST_IMMUNE = new HashMap<>();
    private static final Map<UUID, OwnerUntil> BURN_OWNER = new HashMap<>();
    private static final Map<UUID, HomeState> HOME_CACHE = new HashMap<>();
    private static final Map<UUID, MagmaSpike> PENDING_CLEAVE = new HashMap<>();
    /** 右键技能后 5 秒内，左键在闪电刀/龙息刀基础上额外附带火焰附加 II（到期自动消失）。 */
    private static final Map<UUID, Long> FIRE_BLADE_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> BELL_ECHO_AT = new HashMap<>();
    private static final Set<UUID> STUNNED_MOBS = new HashSet<>();
    private static final List<MagmaSpike> SPIKES = new ArrayList<>();
    private static final Map<UUID, Long> SPIKE_HIT_CD = new HashMap<>();
    /** 附加伤害（落雷/灼烧/地刺/拒死）不得再次触发本事件的主逻辑。 */
    private static final ThreadLocal<Boolean> IN_EXTRA_HIT = ThreadLocal.withInitial(() -> false);

    private static final AttributeModifier REVIVE_ABSORPTION_CAP = new AttributeModifier(
        EndReverie.id("final_blade.revive_absorption_cap"), REVIVE_ABSORPTION,
        AttributeModifier.Operation.ADD_VALUE);

    /** 客户端右键挥砍 / 复活后左键大范围腰斩动画起点（纳秒，System.nanoTime）。 */
    private static long clientSlashStartNanos = Long.MIN_VALUE;
    private static long clientCleaveStartNanos = Long.MIN_VALUE;
    private static long clientRightClickUntilNanos = Long.MIN_VALUE;

    private FinalBladeEvents() {}

    // ==================== 客户端动画信号 ====================

    public static void onClientSlashPressed() {
        clientSlashStartNanos = System.nanoTime();
        // 地刺存在 5 秒（20 段 × 2 tick 生长 + 60 tick 停留），斩击请求窗口与之对齐
        clientRightClickUntilNanos = clientSlashStartNanos + 5_000_000_000L;
    }

    /** 右键→左键时，客户端启动向前方大范围斩击动作（每次右键只播一次）。 */
    public static void onClientAttackPressed() {
        long now = System.nanoTime();
        if (now > clientRightClickUntilNanos) return;
        clientCleaveStartNanos = now;
        clientRightClickUntilNanos = Long.MIN_VALUE;
    }

    /** 客户端是否处于「刚按过右键技能」的腰斩请求窗口（用于发服务端包）。 */
    public static boolean clientCleaveWindowActive() {
        return System.nanoTime() <= clientRightClickUntilNanos;
    }

    /** 0..1 的右键挥砍动画进度；不在动画窗口时返回 -1。 */
    public static float clientSlashProgress() {
        if (clientSlashStartNanos == Long.MIN_VALUE) return -1.0F;
        long elapsed = System.nanoTime() - clientSlashStartNanos;
        float seconds = elapsed / 1_000_000_000.0F;
        if (seconds > 0.55F) {
            clientSlashStartNanos = Long.MIN_VALUE;
            return -1.0F;
        }
        return seconds / 0.55F;
    }

    /** 0..1 的腰斩大范围前斩动画进度；不在动画窗口时返回 -1。 */
    public static float clientCleaveProgress() {
        if (clientCleaveStartNanos == Long.MIN_VALUE) return -1.0F;
        long elapsed = System.nanoTime() - clientCleaveStartNanos;
        float seconds = elapsed / 1_000_000_000.0F;
        if (seconds > 0.6F) {
            clientCleaveStartNanos = Long.MIN_VALUE;
            return -1.0F;
        }
        return seconds / 0.6F;
    }

    // ==================== 状态查询 ====================

    public static boolean isHoldingBlade(@Nullable Player player) {
        return player != null
            && player.getMainHandItem().is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())
            && FinalOchreThunderBladeItem.getCrystals(player.getMainHandItem()) > 0;
    }

    public static @Nullable UUID burnOwnerOf(UUID target) {
        OwnerUntil rec = BURN_OWNER.get(target);
        if (rec == null) return null;
        return rec.expireTick() > System.currentTimeMillis() ? rec.owner() : null;
    }

    private static boolean hasEndStoneHome(Player player) {
        HomeState st = HOME_CACHE.get(player.getUUID());
        return st != null && st.endStone();
    }

    private static boolean hasObsidianHome(Player player) {
        HomeState st = HOME_CACHE.get(player.getUUID());
        return st != null && st.obsidian();
    }

    private static boolean hasWeepingObsidianHome(Player player) {
        HomeState st = HOME_CACHE.get(player.getUUID());
        return st != null && st.weepingObsidian();
    }

    private static int cooldownTicks(Player player, long now) {
        long until = SKILL_COOLDOWN.getOrDefault(player.getUUID(), 0L);
        return (int) Math.max(0L, until - now);
    }

    private static void startCooldown(Player player, long now) {
        int ticks = hasEndStoneHome(player) ? SKILL_COOLDOWN_TICKS / 2 : SKILL_COOLDOWN_TICKS;
        SKILL_COOLDOWN.put(player.getUUID(), now + ticks);
        player.getCooldowns().addCooldown(
            EndReverie.FINAL_OCHRE_THUNDER_BLADE.get().getDefaultInstance(), ticks);
    }

    private static boolean isReviveDoubleActive(Player player, long now) {
        return REVIVE_DOUBLE.getOrDefault(player.getUUID(), 0L) > now;
    }

    /** 玩家当前是否处于死亡复活（拒死回归）状态。 */
    public static boolean isRevived(Player player, long now) {
        return REVIVED_UNTIL.getOrDefault(player.getUUID(), 0L) > now;
    }

    /** 附加一次伤害，临时清零无敌时间并恢复，保证与近战同 tick 的附伤必定实吃。 */
    private static void extraHit(ServerLevel level, LivingEntity target, DamageSource source, float amount) {
        if (!target.isAlive()) return;
        int prev = target.invulnerableTime;
        target.invulnerableTime = 0;
        IN_EXTRA_HIT.set(true);
        try {
            target.hurtServer(level, source, amount);
        } finally {
            target.invulnerableTime = prev;
            IN_EXTRA_HIT.set(false);
        }
    }

    private static DamageSource electricSource(ServerLevel level, Player player) {
        return new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(EndReverie.ELECTRIC_DAMAGE),
            null, player);
    }

    // ==================== 左键天罚 / 格挡 / 主场免伤 ====================

    /**
     * 返回 true 表示取消该次伤害（下蹲格挡、拒死爆炸自身与友军免疫）。
     */
    public static boolean onLivingHurt(LivingHurtEvent event) {
        if (IN_EXTRA_HIT.get()) return false;
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();

        // 0) 拒死回归后 2 秒绝对无敌（涵盖爆炸、环境、实体伤害）
        if (REVIVE_INVULN.getOrDefault(victim.getUUID(), 0L) > now) return true;

        // 1) 拒死爆炸：爆炸中心的使用者及其友军完全免疫
        if (BLAST_IMMUNE.getOrDefault(victim.getUUID(), 0L) > now
            && event.getSource().is(DamageTypeTags.IS_EXPLOSION)) {
            Entity attacker = event.getSource().getEntity();
            if (attacker instanceof Player p
                && BLAST_IMMUNE.getOrDefault(p.getUUID(), 0L) > now
                && TwinTerrorEvents.isFriendlyTo(p.getUUID(), victim)) {
                return true;
            }
        }

        // 2) 下蹲格挡：仅挡有明确攻击者的近战/投射物，完全免伤
        if (victim instanceof Player defender && isHoldingBlade(defender)
            && defender.isCrouching() && cooldownTicks(defender, now) == 0) {
            Entity sourceEntity = event.getSource().getEntity();
            if (sourceEntity instanceof Entity attacker && attacker != defender) {
                event.setAmount(0.0F);
                applyGuardSuccess(level, defender, attacker, now);
                return true;
            }
        }

        // 3) 主场优势·哭泣的黑曜石：10% 固定免伤（主手持刀）
        if (victim instanceof Player player && isHoldingBlade(player)
            && hasWeepingObsidianHome(player)) {
            event.setAmount(event.getAmount() * (1.0F - HOME_DAMAGE_REDUCTION));
        }

        // 4) 左键命中：1.5× 主动伤害 + 落雷/灼烧（或火焰附加 II）
        Entity direct = event.getSource().getDirectEntity();
        Entity owner = event.getSource().getEntity();
        if (!(direct instanceof Player player) || owner != player) return false;
        if (event.getSource().is(DamageTypeTags.IS_PROJECTILE)) return false;
        if (!isHoldingBlade(player) || victim == player) return false;
        if (TwinTerrorEvents.isFriendlyTo(player.getUUID(), victim)) return false;

        // 主场优势·黑曜石：只作用于左键 15 点与右键 40 点这两个主动挥刀伤害
        if (hasObsidianHome(player)) {
            event.setAmount(event.getAmount() * HOME_DAMAGE_MULTIPLIER);
        }

        // 左键本体（常驻）：一半概率闪电刀（落雷 12 点电系直击），一半概率龙息刀（终末龙息灼烧 3 秒）；
        // 即便本次左键同时触发「一刀斩碎」也照常结算，右键后的 5 秒窗口再在其上叠加火焰附加 II
        boolean forceBoth = isReviveDoubleActive(player, now);
        boolean strikeLightning = forceBoth || level.getRandom().nextBoolean();
        boolean strikeBurn = forceBoth || !strikeLightning;
        if (strikeLightning) strikeLightning(level, player, victim);
        if (strikeBurn) applyBurn(level, player, victim, now);

        // 右键技能后的 5 秒窗口内，在闪电刀 / 龙息刀的基础上额外附加火焰附加 II，窗口结束即消失
        if (FIRE_BLADE_UNTIL.getOrDefault(player.getUUID(), 0L) > now) {
            victim.setRemainingFireTicks(Math.max(victim.getRemainingFireTicks(), FIRE_ASPECT_II_TICKS));
            extraHit(level, victim, level.damageSources().onFire(), FIRE_ASPECT_II_DAMAGE);
        }
        return false;
    }

    /** 落雷：纯视觉闪电实体 + 12 点电系直击，不伤自身/友军、不引燃方块、绕开弱避雷针。 */
    private static void strikeLightning(ServerLevel level, Player player, LivingEntity target) {
        LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level);
        bolt.setPos(target.getX(), target.getY(), target.getZ());
        bolt.setVisualOnly(true);
        bolt.getPersistentData().putBoolean(LIGHTNING_TAG, true);
        level.addFreshEntity(bolt);
        extraHit(level, target, electricSource(level, player), LIGHTNING_DAMAGE);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
            target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
            18, 0.45D, 0.9D, 0.45D, 0.02D);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.8F, 1.25F);
    }

    /** 终末龙息灼烧：3 秒、每秒实打实 3 点龙族伤害，水与牛奶不可清除。 */
    private static void applyBurn(ServerLevel level, Player player, LivingEntity target, long now) {
        target.addEffect(new MobEffectInstance(
            EndReverie.FINAL_BLADE_BURN.getHolder().orElseThrow(),
            FinalBladeBurnEffect.DURATION_TICKS, 0, false, false, true));
        // 用 expireTick 分开记录归属，避免不同 tick 的 HashMap 计时误判
        BURN_OWNER.put(target.getUUID(),
            new OwnerUntil(player.getUUID(), System.currentTimeMillis() + 70_000L));
        level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
            target.getX(), target.getY() + 0.9D, target.getZ(),
            16, 0.4D, 0.6D, 0.4D, 0.02D);
    }

    /** 格挡成功：完全免伤，攻击者 2 秒龙刃和鸣，全技能冷却 5 秒（末地石减半）。 */
    private static void applyGuardSuccess(ServerLevel level, Player defender, Entity attacker, long now) {
        if (attacker instanceof LivingEntity living && !TwinTerrorEvents.isFriendlyTo(defender.getUUID(), living)) {
            living.addEffect(new MobEffectInstance(
                EndReverie.FINAL_BLADE_RESONANCE.getHolder().orElseThrow(),
                FinalBladeResonanceEffect.DURATION_TICKS, 0, false, false, true));
            if (living instanceof Mob mob) {
                STUNNED_MOBS.add(mob.getUUID());
                mob.setNoAi(true);
            }
        }
        startCooldown(defender, now);
        defender.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        Vec3 center = defender.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z,
            24, 0.8D, 1.2D, 0.8D, 0.03D);
        level.sendParticles(ParticleTypes.PORTAL, center.x, center.y, center.z,
            28, 0.9D, 1.0D, 0.9D, 0.06D);
        level.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.9F, 1.3F);
    }

    /** 龙刃和鸣期间，玩家攻击者无法主动发起攻击。 */
    public static boolean onLivingAttack(LivingAttackEvent event) {
        Entity source = event.getSource().getEntity();
        if (source instanceof Player player
            && player.hasEffect(EndReverie.FINAL_BLADE_RESONANCE.getHolder().orElseThrow())) {
            return true;
        }
        return false;
    }

    // ==================== 右键：循序渐进三向岩浆地刺 / 复活后左键腰斩 ====================

    /**
     * 右键释放前劈：沿玩家当前朝向、自身前 2 格起，左前 / 正前 / 右前三道岩浆锥刺彼此分开、逐步向外张开，
     * 每 2 tick 向前「拔地而起」一段（共 20 格，第一条仅一格方块，越往前方块越多、最高 15 格）。
     * 仅在可替换/空气位置放置，绝不破坏周围方块。
     */
    public static void tryRightClickSlash(Player player, ItemStack stack) {
        if (!stack.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return;
        if (FinalOchreThunderBladeItem.getCrystals(stack) <= 0) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        if (cooldownTicks(player, now) > 0) return;

        startCooldown(player, now);
        // 释放右键技能后 5 秒内左键额外附带火焰附加 II（仅此窗口，非永驻）
        FIRE_BLADE_UNTIL.put(player.getUUID(), now + FIRE_BLADE_WINDOW_TICKS);
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);

        // 朝向直接取玩家真实视线水平投影，转身后永远在身前生成（不再用反号的 sin/cos 固定方向）
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        if (flat.lengthSqr() < 1.0E-6D) {
            float yawRad = player.getYRot() * ((float) Math.PI / 180.0F);
            flat = new Vec3(-Mth.sin(yawRad), 0.0D, Mth.cos(yawRad));
        }
        Vec3 forward = flat.normalize();
        float yaw = player.getYRot();
        boolean reviveChain = isReviveDoubleActive(player, now);
        MagmaSpike spike = new MagmaSpike(player.getUUID(), now,
            level.dimension(), player.position(), forward, yaw, reviveChain);
        SPIKES.add(spike);
        // 一刀斩碎改为常驻：每次右键放刺后都登记待腰斩，左键随时可斩
        PENDING_CLEAVE.put(player.getUUID(), spike);
        growNextSpikeStep(level, spike, true);

        Vec3 fx = player.getEyePosition().add(forward.scale(3.0D)).add(0.0D, -0.8D, 0.0D);
        level.sendParticles(ParticleTypes.FLAME, fx.x, fx.y, fx.z,
            36, 2.0D, 1.2D, 2.0D, 0.05D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, fx.x, fx.y, fx.z,
            16, 1.5D, 1.0D, 1.5D, 0.02D);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.PLAYERS, 0.9F, 0.55F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.1F, 0.6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.75F, 0.75F);
    }

    /** 服务端挥臂包兜底：复活连招窗口内，将待腰斩的地刺一剑斩碎。 */
    public static void onLeftClickSwing(Player player) {
        tryCleave(player, false);
    }

    /** 客户端左键腰斩请求（专用包）：即使挥空/对空气左键也能可靠触发大范围前斩。 */
    public static void onCleaveRequest(ServerPlayer player) {
        tryCleave(player, true);
    }

    private static void tryCleave(Player player, boolean fromPacket) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!player.getMainHandItem().is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return;
        MagmaSpike spike = PENDING_CLEAVE.get(player.getUUID());
        if (spike == null || spike.detonateTick >= 0L) return;
        long now = level.getGameTime();
        if (!fromPacket && now < spike.startTick + 3L) return;  // 忽略右键当下附带的挥臂包
        // 常驻：不再要求处于复活双触发窗口，任意放刺后左键即可一剑斩碎
        performCleave(level, player, spike, now);
    }

    /**
     * 向前「破土」一段（step = 2..21，共 20 段）：左前 / 正前 / 右前三条方向各长出一根岩浆锥刺。
     * 起步时三列挨得近，横向偏移随距离由 2 格一路张开到 12 格（扇形大展开）；
     * 每列高度与底座半径随距离递增，形成由矮到高、由小到大的山峰状地刺；
     * 每段破土都伴随碎屑向上喷涌、烟尘与低沉地鸣，营造拔地而起的效果。
     */
    private static void growNextSpikeStep(ServerLevel level, MagmaSpike spike, boolean withQuake) {
        int stepIndex = spike.grownSteps++;
        int idx = Math.min(stepIndex, SPIKE_HEIGHT_BY_STEP.length - 1);
        int step = SPIKE_START_DISTANCE + stepIndex;
        int height = SPIKE_HEIGHT_BY_STEP[idx];
        int lateral = SPIKE_LATERAL_BY_STEP[idx];
        int baseRadius = SPIKE_RADIUS_BY_STEP[idx];
        // 水平右向量：正前 = (-sin, cos)，右侧 = (-fz, fx)
        double rx = -spike.forward.z;
        double rz = spike.forward.x;

        Vec3 quakeCenter = null;
        for (int lane = -1; lane <= 1; lane++) {
            double lx = spike.origin.x + spike.forward.x * step + rx * (lateral * lane);
            double lz = spike.origin.z + spike.forward.z * step + rz * (lateral * lane);
            int cx = Mth.floor(lx);
            int cz = Mth.floor(lz);
            int placed = spawnSpikeCone(level, spike, cx, cz, height, baseRadius);
            if (placed > 0) {
                eruptSpikeBurst(level, spike, cx, cz, height, placed);
            }
            if (lane == 0) {
                quakeCenter = new Vec3(cx + 0.5D, spike.origin.y, cz + 0.5D);
            }
        }
        // 每破土一段响一次，20 段连起来就是由近及远、越来越沉的地鸣
        if (withQuake && quakeCenter != null) {
            spikeRumble(level, quakeCenter, 0.55D + idx * 0.085D);
        }
    }

    /**
     * 锥刺破土瞬间的喷涌表现：岩浆碎屑从地面向上弹射、烟尘柱、火焰、熔岩与尖顶电光，
     * 让每一段都像从地里「炸」出来而不是凭空出现。
     */
    private static void eruptSpikeBurst(ServerLevel level, MagmaSpike spike,
                                        int cx, int cz, int height, int placed) {
        double x = cx + 0.5D;
        double z = cz + 0.5D;
        double baseY = spike.origin.y + 0.15D;
        double power = Math.min(2.2D, 0.8D + height * 0.12D);
        // 向上弹射的岩浆块碎屑（正速度 → 明显向上抛射），粒子量回到第一版
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState()),
            x, baseY + 0.2D, z, (int) (10 + placed * 0.35D + power * 6.0D), 0.55D, 0.25D, 0.55D, 0.42D);
        level.sendParticles(ParticleTypes.LAVA, x, baseY + 0.5D, z,
            (int) (2 + power * 2.5D), 0.35D, 0.3D, 0.35D, 0.45D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, baseY + 0.4D, z,
            (int) (5 + power * 5.0D), 0.45D, 0.5D, 0.45D, 0.05D);
        level.sendParticles(ParticleTypes.FLAME, x, baseY + 0.6D, z,
            (int) (5 + power * 5.0D), 0.3D, 0.35D, 0.3D, 0.06D);
        level.sendParticles(ParticleTypes.CLOUD, x, baseY, z,
            (int) (4 + power * 3.0D), 0.75D, 0.06D, 0.75D, 0.04D);
        // 尖顶冲出地面时的电光与龙息余韵
        double tipY = spike.origin.y + height;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, tipY, z,
            (int) (3 + power * 2.0D), 0.3D, 0.35D, 0.3D, 0.06D);
        if (placed >= 20) {
            level.sendParticles(ParticleTypes.END_ROD, x, tipY, z,
                4, 0.25D, 0.4D, 0.25D, 0.03D);
        }
    }

    /**
     * 单根「地刺」：宽底座 + 逐层收窄 + 1 格尖顶，用岩浆块堆成圆锥/菱形金字塔尖刺，
     * 而不是方柱或方墙。中心列最高，外圈四臂按距离逐级变矮并削掉四角（曼哈顿菱形），
     * 只在空气 / 可替换方块处破土，原方块全部记账以便只还原自身。返回本次新放置的方块数。
     */
    private static int spawnSpikeCone(ServerLevel level, MagmaSpike spike,
                                      int cx, int cz, int height, int baseRadius) {
        int placedNow = 0;
        int centerY = Mth.floor(spike.origin.y);
        for (int ox = -baseRadius; ox <= baseRadius; ox++) {
            for (int oz = -baseRadius; oz <= baseRadius; oz++) {
                // 削成菱形（r=1 → 十字 5 列；更大半径则逐级收角），底座更像破土尖锥
                if (Math.abs(ox) + Math.abs(oz) > baseRadius + 1) continue;
                int x = cx + ox;
                int z = cz + oz;
                int baseY = findSpikeBaseY(level, x, centerY, z);
                if (baseY == Integer.MIN_VALUE) continue;
                int ring = Math.max(Math.abs(ox), Math.abs(oz));
                int columnHeight = Math.max(1, height - ring * 2);
                for (int h = 0; h < columnHeight; h++) {
                    BlockPos pos = new BlockPos(x, baseY + h, z);
                    if (pos.getY() > level.getMaxY() - 2) break;
                    if (spike.original.containsKey(pos)) continue;  // 与前后段重叠的列继续向上接脊
                    BlockState prev = level.getBlockState(pos);
                    if (!prev.isAir() && !prev.canBeReplaced()) break;
                    if (prev.hasBlockEntity() || prev.is(Blocks.BEDROCK) || prev.is(Blocks.BARRIER)) break;
                    spike.original.put(pos, prev);
                    level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
                    spike.placed.add(pos);
                    long colKey = BlockPos.asLong(x, 0, z);
                    int[] range = spike.columns.get(colKey);
                    if (range == null) {
                        spike.columns.put(colKey, new int[]{pos.getY(), pos.getY()});
                    } else {
                        if (pos.getY() < range[0]) range[0] = pos.getY();
                        if (pos.getY() > range[1]) range[1] = pos.getY();
                    }
                    placedNow++;
                }
            }
        }
        return placedNow;
    }

    /**
     * 破土烟尘与地鸣：第一版里的低频轰鸣 + 岩浆碎屑/烟尘/火焰扬尘原样保留，
     * 但不再发送任何带位移的爆炸包（镜头与身体的莫名抖动已彻底删除）。
     */
    private static void spikeRumble(ServerLevel level, Vec3 center, double strength) {
        double y = center.y + 0.4D;
        level.playSound(null, center.x, y, center.z,
            SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, (float) (0.35D + strength * 0.3D), 0.55F);
        level.playSound(null, center.x, y, center.z,
            SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.BLOCKS, (float) (0.3D + strength * 0.2D), 0.6F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState()),
            center.x, y, center.z, (int) (10.0D + strength * 14.0D), 1.2D, 0.6D, 1.2D, 0.07D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE,
            center.x, y, center.z, (int) (6.0D + strength * 8.0D), 1.0D, 0.5D, 1.0D, 0.04D);
        level.sendParticles(ParticleTypes.FLAME,
            center.x, y, center.z, (int) (5.0D + strength * 8.0D), 0.9D, 0.4D, 0.9D, 0.04D);
    }

    /** 优先在脚下找实心地面，找不到再向上搜索 3 格以适配坡地。 */
    private static int findSpikeBaseY(ServerLevel level, int x, int centerY, int z) {
        for (int dy = 0; dy >= -6; dy--) {
            BlockState st = level.getBlockState(new BlockPos(x, centerY + dy, z));
            if (st.isAir() || st.is(Blocks.LAVA) || st.is(Blocks.WATER)) continue;
            if (st.isSolid()) return centerY + dy + 1;
        }
        for (int dy = 1; dy <= 3; dy++) {
            BlockState st = level.getBlockState(new BlockPos(x, centerY + dy, z));
            if (st.isAir() || st.is(Blocks.LAVA) || st.is(Blocks.WATER)) continue;
            if (st.isSolid()) return centerY + dy + 1;
        }
        return Integer.MIN_VALUE;
    }

    /** 判断水平坐标是否位于释放者前方扇形内。 */
    private static boolean inFrontSector(Vec3 origin, Vec3 forward,
                                         double x, double z, double maxDist, double minCos) {
        Vec3 to = new Vec3(x - origin.x, 0.0D, z - origin.z);
        double len = to.length();
        if (len > maxDist || len < 1.0E-4D) return false;
        return to.normalize().dot(forward) >= minCos;
    }

    /**
     * 地刺整片危险区伤害：所有已破土的岩浆刺及其外沿一圈（相邻 1 格）都算伤害判定，
     * 站在刺上、被刺顶起或紧贴刺边都会每 {@link #SPIKE_HIT_INTERVAL_TICKS} tick 受到一次龙族伤害并着火。
     */
    private static void damageEntitiesOnSpikes(ServerLevel level, MagmaSpike spike, long now) {
        if (spike.columns.isEmpty()) return;
        Player owner = level.getPlayerByUUID(spike.ownerId);
        double reach = SPIKE_TIP_DISTANCE + 5.0D;
        AABB field = new AABB(
            spike.origin.x - reach, spike.origin.y - 4.0D, spike.origin.z - reach,
            spike.origin.x + reach, spike.origin.y + SPIKE_MAX_HEIGHT + 4.0D, spike.origin.z + reach);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, field)) {
            if (!target.isAlive() || target == owner) continue;
            if (owner != null && TwinTerrorEvents.isFriendlyTo(owner.getUUID(), target)) continue;
            long last = SPIKE_HIT_CD.getOrDefault(target.getUUID(), Long.MIN_VALUE / 4L);
            if (now - last < SPIKE_HIT_INTERVAL_TICKS) continue;
            if (!touchesSpike(spike, target)) continue;
            SPIKE_HIT_CD.put(target.getUUID(), now);
            extraHit(level, target, TwinTerrorEvents.dragonDamageSource(level, null, owner),
                TwinTerrorEvents.dragonDamageFor(target, SPIKE_CONTACT_DAMAGE));
            target.igniteForSeconds(3.0F);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState()),
                target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                8, 0.32D, 0.35D, 0.32D, 0.12D);
            level.sendParticles(ParticleTypes.LAVA,
                target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                2, 0.25D, 0.3D, 0.25D, 0.3D);
            level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.75F, 0.65F);
        }
    }

    /** 依据当前仍在场的岩浆方块重建 `columns` 危险列（腰斩后上半截消失时调用）。 */
    private static void rebuildDangerColumns(ServerLevel level, MagmaSpike spike) {
        spike.columns.clear();
        for (BlockPos pos : spike.placed) {
            if (!level.getBlockState(pos).is(Blocks.MAGMA_BLOCK)) continue;
            long key = BlockPos.asLong(pos.getX(), 0, pos.getZ());
            int[] range = spike.columns.get(key);
            if (range == null) {
                spike.columns.put(key, new int[]{pos.getY(), pos.getY()});
            } else {
                if (pos.getY() < range[0]) range[0] = pos.getY();
                if (pos.getY() > range[1]) range[1] = pos.getY();
            }
        }
    }

    /** 实体是否碰到地刺：自身所在格及四邻/斜邻（外沿一圈）有岩浆刺列，且竖直范围与刺重叠。 */
    private static boolean touchesSpike(MagmaSpike spike, LivingEntity target) {
        double minY = target.getY() - 0.35D;
        double maxY = target.getY() + target.getBbHeight() + 0.35D;
        int bx = Mth.floor(target.getX());
        int bz = Mth.floor(target.getZ());
        // 按实体横向半径把「那一圈」也纳入：宽 0.6 的生物至少检查周围 1 格，大型生物按半径外扩
        int pad = Math.max(1, Mth.ceil(target.getBbWidth() * 0.5D));
        for (int dx = -pad; dx <= pad; dx++) {
            for (int dz = -pad; dz <= pad; dz++) {
                int[] range = spike.columns.get(BlockPos.asLong(bx + dx, 0, bz + dz));
                if (range == null) continue;
                if (maxY < range[0] - 0.6D || minY > range[1] + 1.25D) continue;
                return true;
            }
        }
        return false;
    }

    /**
     * 复活连招：向前方大范围横斩，腰斩眼前全部地刺。
     * 若地刺尚未长完，先在同一 tick 补齐三列锥刺再斩，保证三列完整被腰斩；
     * 上半截化为可见的浮空岩浆块实体缓慢上飘（零掉落、零碰撞、超预算均匀抽样控制实体数），
     * 下半截保留 0.5 秒，到时连同全部浮空块一起炸没并只清除地刺。
     */
    private static void performCleave(ServerLevel level, Player player, MagmaSpike spike, long now) {
        PENDING_CLEAVE.remove(player.getUUID());
        while (spike.grownSteps < SPIKE_STEPS) {
            growNextSpikeStep(level, spike, false);
        }
        spike.cleaveTick = now;
        spike.detonateTick = now + CLEAVE_FUSE_TICKS;
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);

        Map<BlockPos, List<BlockPos>> columns = new LinkedHashMap<>();
        for (BlockPos pos : spike.placed) {
            if (!level.getBlockState(pos).is(Blocks.MAGMA_BLOCK)) continue;
            if (!inFrontSector(spike.origin, spike.forward,
                pos.getX() + 0.5D, pos.getZ() + 0.5D,
                SPIKE_CLEAVE_RADIUS, SPIKE_SECTOR_COS)) continue;
            columns.computeIfAbsent(new BlockPos(pos.getX(), 0, pos.getZ()), k -> new ArrayList<>()).add(pos);
        }
        int cutColumns = 0;
        int carvedBlocks = 0;
        for (List<BlockPos> column : columns.values()) {
            column.sort(java.util.Comparator.comparingInt(BlockPos::getY));
            // 腰斩线定在每列下部 65% 处：上部约 35%（全刺约 586 格）飘起，数量控制在五六百、不遮视野
            int cut = Math.max(1, (int) Math.round(column.size() * CLEAVE_CUT_FRACTION));
            cut = Math.min(cut, column.size());
            if (cut >= column.size()) continue;
            cutColumns++;
            // 切口处迸出岩浆碎屑，强调「腰斩」那一线
            BlockPos cutPos = column.get(cut);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState()),
                cutPos.getX() + 0.5D, cutPos.getY() + 0.1D, cutPos.getZ() + 0.5D,
                2, 0.28D, 0.12D, 0.28D, 0.05D);
            // 上半截逐格化为无重力浮空块：此刻先悬停在原位，等横斩弧光展开完再一起上飘
            spike.riseSources.add(new Vec3(cutPos.getX() + 0.5D, cutPos.getY() + 0.5D, cutPos.getZ() + 0.5D));
            for (int i = cut; i < column.size(); i++) {
                BlockPos pos = column.get(i);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                spawnFloatingSpikeBlock(level, spike, pos);
                carvedBlocks++;
            }
        }

        // 斩去上半截后重建危险列，避免残留的半空判定继续伤人
        rebuildDangerColumns(level, spike);

        // 横斩弧光第 0 段：先只展开中心一段（其余两翼随后每 tick 向外掀开），强调「先展开、再飘起」
        Vec3 mid = spike.origin.add(spike.forward.scale(10.5D));
        emitCleaveArcSegment(level, spike, 0);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 2.0F, 0.65F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.8F, 0.75F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.3F, 0.9F);
        spikeRumble(level, mid.add(0.0D, 1.0D, 0.0D), 1.5D);
        EndReverie.logInfo("[FinalBlade] cleave: sliced " + cutColumns + " columns, "
            + carvedBlocks + " carved blocks, " + spike.floaters.size() + " rising blocks");
    }

    /**
     * 横斩弧光分段展开：把横跨 20 格地刺的弧光按「离中心由近到远」切成 {@link #CLEAVE_UNFOLD_TICKS} 段，
     * 第 0 段在斩击瞬间出现，之后每 tick 向外再展开一段，形成剑弧横扫掀开两翼的动态。
     */
    private static void emitCleaveArcSegment(ServerLevel level, MagmaSpike spike, int segment) {
        int seg = Mth.clamp(segment, 0, CLEAVE_UNFOLD_TICKS - 1);
        double half = 13.0D;
        double bandWidth = half / CLEAVE_UNFOLD_TICKS;
        Vec3 mid = spike.origin.add(spike.forward.scale(10.5D));
        Vec3 right = new Vec3(-spike.forward.z, 0.0D, spike.forward.x);
        for (int i = 0; i <= 56; i++) {
            double t = i / 56.0D;
            double lateral = -half + half * 2.0D * t;
            int band = Math.min(CLEAVE_UNFOLD_TICKS - 1, (int) (Math.abs(lateral) / bandWidth));
            if (band != seg) continue;
            double arcY = 3.0D + Math.cos((t - 0.5D) * Math.PI) * 1.8D;
            double x = mid.x + right.x * lateral;
            double y = spike.origin.y + arcY;
            double z = mid.z + right.z * lateral;
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            if (i % 2 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 2, 0.12D, 0.12D, 0.12D, 0.03D);
            }
            if (i % 3 == 0) {
                level.sendParticles(ParticleTypes.FLAME, x, y - 0.2D, z, 2, 0.15D, 0.15D, 0.15D, 0.02D);
            }
            // 每段中心再补一簇扩散电光与火焰，让弧光显得越掀越开
            if (i % 12 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z,
                    14, 1.1D, 0.5D, 1.1D, 0.02D);
                level.sendParticles(ParticleTypes.FLAME, x, y - 0.1D, z,
                    10, 0.9D, 0.45D, 0.9D, 0.04D);
            }
        }
    }

    /** 展开结束：把悬停的浮空岩浆块一起点上飘初速度（同一 tick 全部起飞，保证整齐划一）。 */
    private static void startFloaterRise(ServerLevel level, MagmaSpike spike) {
        spike.riseStarted = true;
        int n = Math.min(spike.floaters.size(), spike.floaterRiseVel.size());
        for (int i = 0; i < n; i++) {
            net.minecraft.world.entity.item.FallingBlockEntity f = spike.floaters.get(i);
            if (!f.isAlive()) continue;
            Vec3 vel = spike.floaterRiseVel.get(i);
            f.setDeltaMovement(vel);
            f.hurtMarked = true;   // 立刻把速度同步给客户端，避免端间飘起时机不一致
        }
    }

    /**
     * 腰斩被斩飞上半截的其中一格：生成可见的浮空岩浆块实体。
     * 出生时先关闭重力、碰撞与掉落并保持静止（悬停在原位），待弧光展开完毕由
     * {@link #startFloaterRise} 统一赋予上飘速度；加兜底过期标记，异常退出会被自动清理。
     */
    private static void spawnFloatingSpikeBlock(ServerLevel level, MagmaSpike spike, BlockPos pos) {
        net.minecraft.world.entity.item.FallingBlockEntity floater =
            net.minecraft.world.entity.item.FallingBlockEntity.fall(
                level, pos, Blocks.MAGMA_BLOCK.defaultBlockState());
        floater.noPhysics = true;                 // 跳过碰撞与落地检测，tick 开销极低
        floater.setNoGravity(true);               // 不落回地面
        floater.disableDrop();                    // 绝不掉落方块物品
        floater.setInvulnerable(true);
        // 兜底过期标记：异常退出重进存档后由 sweepOrphanFloaters 自动清理
        floater.addTag(FLOATER_TAG_PREFIX + (level.getGameTime() + 100L));
        double ox = pos.getX() + 0.5D - spike.origin.x;
        double oz = pos.getZ() + 0.5D - spike.origin.z;
        double len = Math.sqrt(ox * ox + oz * oz);
        double drift = len > 1.0E-4D ? 0.022D + level.getRandom().nextDouble() * 0.014D : 0.0D;
        double vx = (len > 1.0E-4D ? ox / len * drift : 0.0D)
            + (level.getRandom().nextDouble() - 0.5D) * 0.012D;
        double vz = (len > 1.0E-4D ? oz / len * drift : 0.0D)
            + (level.getRandom().nextDouble() - 0.5D) * 0.012D;
        double vy = 0.11D + level.getRandom().nextDouble() * 0.05D;
        floater.setDeltaMovement(Vec3.ZERO);      // 先悬停，等横斩弧光展开完再一起上飘
        floater.setYRot(level.getRandom().nextFloat() * 360.0F);
        spike.floaters.add(floater);
        spike.floaterRiseVel.add(new Vec3(vx, vy, vz));
    }

    /** 兜底清理：带浮空标记且已过期的残留碎块实体（异常退出/读档遗留），整批收集后再移除避免并发修改。 */
    private static void sweepOrphanFloaters(ServerLevel level) {
        long now = level.getGameTime();
        java.util.List<net.minecraft.world.entity.Entity> dead = null;
        for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
            if (!(e instanceof net.minecraft.world.entity.item.FallingBlockEntity)) continue;
            for (String tag : e.getTags()) {
                if (!tag.startsWith(FLOATER_TAG_PREFIX)) continue;
                try {
                    if (now > Long.parseLong(tag.substring(FLOATER_TAG_PREFIX.length()))) {
                        if (dead == null) dead = new ArrayList<>();
                        dead.add(e);
                    }
                } catch (NumberFormatException ignored) {
                    // 非本模组格式的标记，忽略
                }
                break;
            }
        }
        if (dead != null) {
            for (net.minecraft.world.entity.Entity e : dead) {
                e.discard();
            }
        }
    }

    /**
     * 腰斩后 0.5 秒融合阶段：被斩飞的上半截一边以浮空岩浆块整块上飘，
     * 一边从切口喷出上飘的岩浆碎屑、火星与烟尘（第一版表现，原样恢复）。
     */
    private static void emitRisingSpikeDust(ServerLevel level, MagmaSpike spike, long now) {
        if (spike.riseSources.isEmpty()) return;
        int riseTicks = Math.max(1, CLEAVE_FUSE_TICKS - CLEAVE_UNFOLD_TICKS);
        long riseStart = spike.cleaveTick + CLEAVE_UNFOLD_TICKS;
        int tickIndex = (int) Mth.clamp(now - riseStart, 0L, (long) riseTicks);
        float progress = Math.min(1.0F, tickIndex / (float) riseTicks);
        double lift = 0.15D + progress * 1.1D;    // 与浮空块实际上飘高度（约 0.9~1.3 格）保持一致
        int stride = 4;
        for (int i = (tickIndex * 3) % stride; i < spike.riseSources.size(); i += stride) {
            Vec3 p = spike.riseSources.get(i);
            double y = p.y + lift;
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                    ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState()),
                p.x, y, p.z, 2, 0.24D, 0.28D, 0.24D, 0.012D);
            if ((i + tickIndex) % 2 == 0) {
                level.sendParticles(ParticleTypes.FLAME, p.x, y + 0.15D, p.z,
                    1, 0.2D, 0.28D, 0.2D, 0.01D);
            }
            if ((i + tickIndex) % 5 == 0) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, y, p.z,
                    1, 0.22D, 0.22D, 0.22D, 0.006D);
            }
        }
    }

    /**
     * 腰斩满 0.5 秒后爆炸：同一 tick 内一起清掉「上面的浮空岩浆块」和「下面残留的地刺方块」，
     * 绝不掉任何物品，再对面前敌人造成 50/65 点龙族伤害与三列同步爆炸粒子。
     */
    private static void detonateSpike(ServerLevel level, MagmaSpike spike) {
        // 上半截浮空块与下半截残留方块必须在同一 tick 一起消失，避免「下面先没、上面还飘着」
        for (net.minecraft.world.entity.item.FallingBlockEntity f : spike.floaters) {
            if (f.isAlive()) f.discard();
        }
        spike.floaters.clear();
        spike.floaterRiseVel.clear();
        spike.riseSources.clear();
        restoreSpikeBlocks(level, spike);

        Player owner = level.getPlayerByUUID(spike.ownerId);
        AABB sectorBox = new AABB(
            spike.origin.x - SPIKE_SECTOR_RADIUS - 1.0D, spike.origin.y - 4.0D, spike.origin.z - SPIKE_SECTOR_RADIUS - 1.0D,
            spike.origin.x + SPIKE_SECTOR_RADIUS + 1.0D, spike.origin.y + SPIKE_MAX_HEIGHT + 4.0D,
            spike.origin.z + SPIKE_SECTOR_RADIUS + 1.0D);
        long nowTick = level.getGameTime();
        float base = SLASH_DAMAGE;
        if (owner != null && isRevived(owner, nowTick)) {
            base += REVIVE_CLEAVE_BONUS;   // 死亡复活状态下额外 +15 点
        }
        if (owner != null && hasObsidianHome(owner)) {
            base *= HOME_DAMAGE_MULTIPLIER;
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, sectorBox)) {
            if (target == owner || !target.isAlive()) continue;
            if (owner != null && TwinTerrorEvents.isFriendlyTo(owner.getUUID(), target)) continue;
            if (!inFrontSector(spike.origin, spike.forward,
                target.getX(), target.getZ(), SPIKE_SECTOR_RADIUS, SPIKE_SECTOR_COS)) continue;
            extraHit(level, target, TwinTerrorEvents.dragonDamageSource(level, null, owner),
                TwinTerrorEvents.dragonDamageFor(target, base));
        }

        // 三列地刺同时炸开的粒子与轰鸣：只还原地刺，不触发任何方块爆炸
        Vec3 mid = spike.origin.add(spike.forward.scale(10.5D)).add(0.0D, 1.5D, 0.0D);
        Vec3 right = new Vec3(-spike.forward.z, 0.0D, spike.forward.x);
        for (int lane = -1; lane <= 1; lane++) {
            Vec3 c = spike.origin.add(spike.forward.scale(10.5D))
                .add(right.scale(lane * 7.0D)).add(0.0D, 1.5D, 0.0D);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z,
                3, 1.4D, 1.2D, 1.4D, 0.0D);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z,
                80, 4.0D, 3.0D, 4.0D, 0.08D);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z,
                34, 3.8D, 2.6D, 3.8D, 0.03D);
            level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                c.x, c.y, c.z, 34, 3.8D, 2.6D, 3.8D, 0.05D);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState()),
                c.x, c.y, c.z, 60, 4.0D, 3.0D, 4.0D, 0.09D);
        }
        level.playSound(null, mid.x, mid.y, mid.z,
            SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.2F, 0.8F);
        level.playSound(null, mid.x, mid.y, mid.z,
            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.2F, 1.1F);
        level.playSound(null, mid.x, mid.y, mid.z,
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.6F, 0.85F);
        spikeRumble(level, mid, 1.9D);
    }

    /** 只还原本技能放置的岩浆方块，绝不改动周围其他方块。 */
    private static void restoreSpikeBlocks(ServerLevel level, MagmaSpike spike) {
        // 防御性清理：任何路径还原地刺时都不允许残留浮空碎块
        for (net.minecraft.world.entity.item.FallingBlockEntity f : spike.floaters) {
            if (f.isAlive()) f.discard();
        }
        spike.floaters.clear();
        spike.floaterRiseVel.clear();
        for (Map.Entry<BlockPos, BlockState> entry : spike.original.entrySet()) {
            if (level.getBlockState(entry.getKey()).is(Blocks.MAGMA_BLOCK)) {
                level.setBlock(entry.getKey(), entry.getValue(), 2);
            }
        }
    }

    // ==================== 终焉之刻·拒死回归 ====================

    /** 血量归零瞬间拦下死亡，引爆一颗绑定终焉龙晶并复活。 */
    public static boolean onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;

        ItemStack stack = player.getMainHandItem();
        net.minecraft.world.InteractionHand hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        if (!stack.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) {
            stack = player.getOffhandItem();
            hand = net.minecraft.world.InteractionHand.OFF_HAND;
        }
        if (!stack.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return false;
        int crystals = FinalOchreThunderBladeItem.getCrystals(stack);
        if (crystals <= 0) return false;

        long now = level.getGameTime();
        UUID uuid = player.getUUID();
        int left = crystals - 1;

        // 1) 引爆绑定龙晶：完整复用终焉龙晶大爆炸（弹坑/结晶铺层/根须），玩家与友军免伤
        BLAST_IMMUNE.put(uuid, now + 30L);
        EndDragonCrystalBlast.detonate(level, player.position(), player, player);
        Vec3 c = player.position();
        level.sendParticles(ParticleTypes.PORTAL, c.x, c.y + 1.0D, c.z,
            440, 16.0D, 12.0D, 16.0D, 0.9D);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.0D, c.z,
            200, 12.0D, 10.0D, 12.0D, 0.6D);
        level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F), c.x, c.y + 1.0D, c.z,
            160, 10.0D, 8.0D, 10.0D, 0.3D);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1.0D, c.z,
            6, 1.0D, 1.0D, 1.0D, 0.0D);
        level.playSound(null, c.x, c.y, c.z,
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 2.0F, 0.7F);
        // 复活钟声：厚重宏亮 + 回荡约一秒（0.4 秒后再补一记回音）
        level.playSound(null, c.x, c.y, c.z,
            SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 3.0F, 0.9F);
        level.playSound(null, c.x, c.y, c.z,
            SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.6F, 1.25F);
        BELL_ECHO_AT.put(uuid, now + 8L);

        // 2) 回 50% 最大生命 + 2 秒绝对无敌 + 全套增益
        player.setHealth(player.getMaxHealth() * REVIVE_HEALTH_FRACTION);
        player.invulnerableTime = Math.max(player.invulnerableTime, REVIVE_INVULN_TICKS);
        REVIVE_INVULN.put(uuid, now + REVIVE_INVULN_TICKS);
        grantReviveBuffs(player, now);
        REVIVE_DOUBLE.put(uuid, now + REVIVE_DOUBLE_TICKS);
        REVIVED_UNTIL.put(uuid, now + REVIVE_BUFF_TICKS);

        // 3) 消耗一颗龙晶与一半耐久；两颗耗尽转为破损的裁世之刃
        if (left > 0) {
            FinalOchreThunderBladeItem.setCrystals(stack, left);
        } else {
            replaceWithBroken(player, hand, stack);
        }
        EndReverie.logInfo("[FinalBlade] refuse-death triggered for " + uuid
            + ", crystals left=" + left);
        // Forge 7 CancellableEventBus：返回 true 取消死亡
        return true;
    }

    private static void grantReviveBuffs(Player player, long now) {
        player.addEffect(new MobEffectInstance(
            MobEffects.STRENGTH, REVIVE_BUFF_TICKS, 2, false, false, true));
        player.addEffect(new MobEffectInstance(
            MobEffects.RESISTANCE, REVIVE_BUFF_TICKS, 0, false, false, true));
        player.addEffect(new MobEffectInstance(
            MobEffects.REGENERATION, REVIVE_REGEN_TICKS, 0, false, false, true));

        AttributeInstance max = player.getAttribute(Attributes.MAX_ABSORPTION);
        if (max != null && !max.hasModifier(REVIVE_ABSORPTION_CAP.id())) {
            max.addTransientModifier(REVIVE_ABSORPTION_CAP);
        }
        player.setAbsorptionAmount(REVIVE_ABSORPTION);
        REVIVE_ABSORPTION_UNTIL.put(player.getUUID(),
            now + REVIVE_BUFF_TICKS + 20L);
    }

    private static void replaceWithBroken(Player player, net.minecraft.world.InteractionHand hand, ItemStack old) {
        ItemStack broken = new ItemStack(EndReverie.BROKEN_FINAL_OCHRE_THUNDER_BLADE.get());
        if (broken.getMaxDamage() > 0) broken.setDamageValue(broken.getMaxDamage());
        // 仅复制附魔/改名，不复制龙晶
        if (old.has(net.minecraft.core.component.DataComponents.ENCHANTMENTS)) {
            broken.set(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                old.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS));
        }
        if (old.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            broken.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                old.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME));
        }
        player.setItemInHand(hand, broken);
    }

    // ==================== 主场优势 / 状态维护 ====================

    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (!(player.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        UUID uuid = player.getUUID();

        // 10 点黄血：3 分钟上限维持，每 2 秒回复 1 点，到期清理
        Long absorbUntil = REVIVE_ABSORPTION_UNTIL.get(uuid);
        if (absorbUntil != null) {
            if (now < absorbUntil) {
                AttributeInstance max = player.getAttribute(Attributes.MAX_ABSORPTION);
                if (max != null && !max.hasModifier(REVIVE_ABSORPTION_CAP.id())) {
                    max.addTransientModifier(REVIVE_ABSORPTION_CAP);
                }
                if (player.tickCount % 40 == 0 && player.getAbsorptionAmount() < REVIVE_ABSORPTION) {
                    player.setAbsorptionAmount(Math.min(REVIVE_ABSORPTION,
                        player.getAbsorptionAmount() + 1.0F));
                }
            } else {
                REVIVE_ABSORPTION_UNTIL.remove(uuid);
                AttributeInstance max = player.getAttribute(Attributes.MAX_ABSORPTION);
                if (max != null && max.hasModifier(REVIVE_ABSORPTION_CAP.id())) {
                    max.removeModifier(REVIVE_ABSORPTION_CAP.id());
                    player.setAbsorptionAmount(0.0F);
                }
            }
        }

        if (isHoldingBlade(player) && player.tickCount % 20 == 0) {
            HOME_CACHE.put(uuid, scanHome(level, player));
        } else if (!isHoldingBlade(player)) {
            HOME_CACHE.remove(uuid);
        }

        // 复活钟声回音：0.4 秒后再响一记，使钟鸣回荡约一秒
        Long echoAt = BELL_ECHO_AT.get(uuid);
        if (echoAt != null && now >= echoAt) {
            BELL_ECHO_AT.remove(uuid);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.3F, 1.06F);
        }

        // 龙刃和鸣的玩家：强制松开正在使用的物品（移动与交互由输入拦截 Mixin 封锁）
        if (player.hasEffect(EndReverie.FINAL_BLADE_RESONANCE.getHolder().orElseThrow())
            && player.isUsingItem()) {
            player.releaseUsingItem();
        }

        if (player.tickCount % 200 == 0) {
            long wall = System.currentTimeMillis();
            BURN_OWNER.entrySet().removeIf(e -> e.getValue().expireTick() <= wall);
            SKILL_COOLDOWN.entrySet().removeIf(e -> e.getValue() < now - 200L);
            REVIVE_DOUBLE.entrySet().removeIf(e -> e.getValue() < now - 200L);
            REVIVED_UNTIL.entrySet().removeIf(e -> e.getValue() < now - 200L);
            FIRE_BLADE_UNTIL.entrySet().removeIf(e -> e.getValue() < now - 200L);
            REVIVE_INVULN.entrySet().removeIf(e -> e.getValue() < now - 200L);
            BLAST_IMMUNE.entrySet().removeIf(e -> e.getValue() < now - 200L);
            BELL_ECHO_AT.entrySet().removeIf(e -> e.getValue() < now - 200L);
        }
    }

    /**
     * 半径 50 格内检测三类主场方块。旧实现每次扫描要逐格 getBlockState 约三万次（每秒一次），
     * 是持刀时卡顿的主要来源；现改为遍历覆盖范围内的区块分区（16×16×16），
     * 先用 {@code LevelChunkSection.maybeHas} 只查调色板，仅当分区调色板里确实有目标方块时才置位，
     * 开销从约三万次方块查询降到几十次调色板查询。
     */
    private static HomeState scanHome(ServerLevel level, Player player) {
        double px = player.getX();
        double pz = player.getZ();
        int minY = Math.max(level.getMinY(), Mth.floor(player.getY()) - 8);
        int maxY = Math.min(level.getMaxY() - 1, Mth.floor(player.getY()) + 8);
        int minSecY = minY >> 4;
        int maxSecY = maxY >> 4;
        int minCx = Mth.floor(px - HOME_RADIUS) >> 4;
        int maxCx = Mth.floor(px + HOME_RADIUS) >> 4;
        int minCz = Mth.floor(pz - HOME_RADIUS) >> 4;
        int maxCz = Mth.floor(pz + HOME_RADIUS) >> 4;
        double rSq = HOME_RADIUS * HOME_RADIUS;
        boolean weeping = false, obsidian = false, endStone = false;

        for (int cx = minCx; cx <= maxCx && !(weeping && obsidian && endStone); cx++) {
            for (int cz = minCz; cz <= maxCz && !(weeping && obsidian && endStone); cz++) {
                // 分区到玩家的水平最近距离，超出半径直接跳过整列分区
                int secX = cx << 4;
                int secZ = cz << 4;
                double nx = Math.max(secX, Math.min(px, secX + 15.0D));
                double nz = Math.max(secZ, Math.min(pz, secZ + 15.0D));
                double ddx = nx - px;
                double ddz = nz - pz;
                if (ddx * ddx + ddz * ddz > rSq) continue;
                net.minecraft.world.level.chunk.LevelChunkSection[] sections = level.getChunk(cx, cz).getSections();
                for (int sy = minSecY; sy <= maxSecY; sy++) {
                    int idx = level.getSectionIndexFromSectionY(sy);
                    if (idx < 0 || idx >= sections.length) continue;
                    net.minecraft.world.level.chunk.LevelChunkSection section = sections[idx];
                    if (section == null || section.hasOnlyAir()) continue;
                    if (!weeping && section.maybeHas(st -> st.is(Blocks.CRYING_OBSIDIAN))) weeping = true;
                    if (!obsidian && section.maybeHas(st -> st.is(Blocks.OBSIDIAN))) obsidian = true;
                    if (!endStone && section.maybeHas(st -> st.is(Blocks.END_STONE))) endStone = true;
                    if (weeping && obsidian && endStone) break;
                }
            }
        }
        return new HomeState(weeping, obsidian, endStone);
    }

    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        Level level = event.level();
        if (level.isClientSide()) return;
        ServerLevel server = (ServerLevel) level;
        long now = server.getGameTime();
        // 每 10 秒兜底扫一次异常遗留的浮空碎块（正常流程由爆炸当场清理）
        if ((now % 200L) == 0L) sweepOrphanFloaters(server);

        // 循序渐进生长 / 腰斩 0.5 秒后爆炸 / 3 秒自然还原
        for (int i = SPIKES.size() - 1; i >= 0; i--) {
            MagmaSpike spike = SPIKES.get(i);
            // 地刺只在创建它的维度生长/伤害/爆炸，避免跨维度重复推进
            if (!spike.dimension.equals(server.dimension())) continue;
            if (spike.detonateTick < 0L
                && spike.grownSteps < SPIKE_STEPS
                && now >= spike.startTick + (long) spike.grownSteps * SPIKE_GROW_TICKS) {
                growNextSpikeStep(server, spike, true);
            }
            if (spike.detonateTick >= 0L) {
                // 腰斩三段式：① 弧光展开（浮空块悬停）→ ② 浮空块上飘 → ③ 满 0.5 秒爆炸，上下方块同 tick 一起消失
                if (now >= spike.detonateTick) {
                    detonateSpike(server, spike);
                    PENDING_CLEAVE.remove(spike.ownerId);
                    SPIKES.remove(i);
                } else {
                    int elapsed = (int) Math.max(0L, now - spike.cleaveTick);
                    if (elapsed < CLEAVE_UNFOLD_TICKS) {
                        // 展开阶段：第 0 段已在斩击瞬间放出，这里逐 tick 掀开后续弧光段
                        if (elapsed >= 1) emitCleaveArcSegment(server, spike, elapsed);
                    } else {
                        // 上飘阶段：展开结束的同一 tick 统一点火起飞，之后浮空块凭自身速度上飘
                        if (!spike.riseStarted) startFloaterRise(server, spike);
                        emitRisingSpikeDust(server, spike, now);
                        if ((now & 1L) == 0L) damageEntitiesOnSpikes(server, spike, now);
                    }
                }
                continue;
            }
            // 整片岩浆地刺（含外沿一圈）都带伤害判定；判定间隔 0.5 秒，隔 tick 扫描一次即可
            if ((now & 1L) == 0L) damageEntitiesOnSpikes(server, spike, now);
            if (now >= spike.expireTick) {
                restoreSpikeBlocks(server, spike);
                PENDING_CLEAVE.remove(spike.ownerId);
                SPIKES.remove(i);
            }
        }
    }

    /** 龙刃和鸣到期时恢复怪物/末影龙的 AI。 */
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        restoreAiIfStunned(event.getEntity(), event.getEffectInstance().getEffect().value());
    }

    /** 终末龙息灼烧不可被水、牛奶或任何常规清除移除；龙刃和鸣被移除时恢复 AI。 */
    public static boolean onEffectRemove(MobEffectEvent.Remove event) {
        restoreAiIfStunned(event.getEntity(), event.getEffect());
        return event.getEffect() == EndReverie.FINAL_BLADE_BURN.get();
    }

    private static void restoreAiIfStunned(LivingEntity entity, net.minecraft.world.effect.MobEffect effect) {
        if (effect != EndReverie.FINAL_BLADE_RESONANCE.get() || !(entity instanceof Mob mob)) return;
        if (STUNNED_MOBS.remove(mob.getUUID())) {
            mob.setNoAi(false);
        }
    }
}
