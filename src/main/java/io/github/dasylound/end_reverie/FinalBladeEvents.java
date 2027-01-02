package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.FinalOchreThunderBladeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
 * <p><b>下蹲格挡</b>：仅挡有明确攻击者的近战/投射物，完全免伤；攻击者吃 10 秒「龙刃和鸣」
 * （禁操作 + ARMOR ×0.9）；成功后全技能冷却 5 秒，并召唤天罚撞击坑。
 * <p><b>天罚撞击坑</b>：仅「下蹲格挡成功」即刻触发（无需任何左键），攻击者所在位置直接落地——
 * 震撼爆炸（巨响 + 强光 + 5.5 秒连环冲击波震荡），随后生成撞击坑地形：中心一圈 20×20 的
 * 浅坑（坑底岩浆熔渣 + 环形山缘），四周放射状生长倾斜错落的岩浆块尖刺（倒向外侧、彼此错落），
 * 最长可达 100 格，一直蔓延到 200×200；范围内的除玩家外所有生物受到 200 点伤害。
 * 地形分 tick 铺设，对设备性能友好；施放者与其友军全程免受爆炸 / 火焰 / 岩浆 / 卡方伤害。
 * <p><b>右键</b>：双手持剑躬身前劈（第一版手感）：身前起前 / 左斜前（±30°）/ 右斜前
 * 三道岩浆地刺瞬间拔地而起（中段高、两端略低，最高 10 格，各延伸 10 格），
 * 前方 ±35°、半径 8 格扇形一次结算 40 点龙族伤害；3 秒后原样还原，绝不破坏周围方块；
 * 冷却 5 秒，期间左键附带火焰附加 II。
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
    public static final int SPIKE_DURATION_TICKS = 60;       // 放出后自然存在 3 秒（第一版节奏）
    public static final int SPIKE_STEPS = 10;                // 三向地刺各向外延伸 10 格
    public static final int SPIKE_MAX_HEIGHT = 10;           // 中段最高 10 格（第一版）
    public static final double SPIKE_SECTOR_RADIUS = 8.0D;   // 前方 ±35°、半径 8 格扇形
    public static final float SPIKE_SECTOR_DAMAGE = 40.0F;   // 扇形一次结算的龙族伤害（第一版 40 点）
    public static final float SPIKE_CONTACT_DAMAGE = 8.0F;  // 站在地刺上/紧贴地刺每 0.5 秒受到的龙族伤害
    public static final int SPIKE_HIT_INTERVAL_TICKS = 10;
    public static final double SPIKE_CLEAVE_RADIUS = 26.0D;  // 覆盖整条地刺 + 底座
    public static final double SPIKE_SECTOR_COS = Math.cos(Math.toRadians(35.0D));
    public static final int CLEAVE_FUSE_TICKS = 10;          // 腰斩后满 0.5 秒爆炸
    public static final int CLEAVE_UNFOLD_TICKS = 2;         // 前 2 tick：横斩弧光由中心向两翼展开（方块悬停）
    public static final double CLEAVE_CUT_FRACTION = 0.65D;  // 每列保留下部 65%，上部约 35%（≈586 格）化浮空飘起
    private static final String FLOATER_TAG_PREFIX = "end_reverie_float_at:"; // 兜底过期清理标记
    public static final int REVIVE_INVULN_TICKS = 40;        // 复活后 2 秒绝对无敌
    public static final float FIRE_ASPECT_II_DAMAGE = 2.0F;
    public static final int FIRE_ASPECT_II_TICKS = 80;       // 4 秒
    public static final int FIRE_BLADE_WINDOW_TICKS = 100;   // 右键技能后火焰附加仅持续 5 秒（非永驻）

    // ==================== 天罚撞击坑（格挡完毕即落地成坑；不再有坠落陨石实体） ====================
    public static final int CRATER_BOWL_RADIUS = 10;          // 中心 20×20 撞击坑浅坑
    public static final int CRATER_BOWL_MAX_DEPTH = 8;
    public static final int CRATER_RADIUS = 100;              // 尖刺地形蔓延到 200×200
    public static final int CRATER_MAX_SPIKE_LENGTH = 100;    // 斜尖刺最长 100 格
    public static final int CRATER_RAYS = 36;                 // 放射状尖刺轮辐数
    public static final int CRATER_BOWL_COLUMNS_PER_TICK = 60;
    public static final int CRATER_SPIKE_BLOCKS_PER_TICK = 240; // 分 tick 铺设，保障流畅
    public static final float CRATER_DAMAGE = 200.0F;         // 范围内非玩家生物受到 200 点伤害
    public static final int METEOR_MAX_CONCURRENT = 3;
    public static final int METEOR_SHOCKWAVE_TICKS = 110;     // 落地后 5.5 秒连环冲击震荡
    public static final int METEOR_SHOCKWAVES_PER_TICK = 5;
    public static final int METEOR_SHIELD_TICKS = 700;        // 施放者与友军免受爆炸/火焰/岩浆/卡方伤害

    /** 龙晶 / 灼烧归属 / 免伤窗口等按 tick 计时的状态。 */
    private record OwnerUntil(UUID owner, long expireTick) {}
    private record HomeState(boolean weepingObsidian, boolean obsidian, boolean endStone) {}

    /** 一次三向岩浆地刺：右键瞬间成型、可被腰斩、只还原自身方块。 */
    private static final class MagmaSpike {
        final UUID ownerId;
        final long startTick;
        final long expireTick;
        final net.minecraft.resources.ResourceKey<Level> dimension;
        final Vec3 origin;
        final Vec3 forward;
        final float yaw;
        final boolean reviveChain;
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
            // 右键瞬间成型，保持 3 秒
            this.expireTick = startTick + SPIKE_DURATION_TICKS;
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
    /**
     * 复活钟声：与爆炸声同级（爆炸 GENERIC_EXPLODE 约 4.0）甚至更响，且用 BLOCKS 声道
     * （不再用 PLAYERS 声道——玩家把“玩家”音量调低时旧钟声会被静音，爆炸却照响）。
     * 首响后按 atTick 依次补 4 记回声，每记带 BELL_RESONATE 共振，尾韵绵延 3 秒以上。
     */
    private static final SoundSource REVIVE_BELL_SOURCE = SoundSource.BLOCKS;
    private static final float REVIVE_BELL_VOLUME = 5.2F;
    private static final float REVIVE_BELL_PITCH = 0.68F;
    /** 首响之后每一记回声：{延迟 tick, 音量, 音高, 共振音量}。 */
    private static final float[][] REVIVE_BELL_ECHOES = {
        {10F, 4.4F, 0.70F, 3.4F},
        {22F, 3.6F, 0.73F, 2.8F},
        {36F, 2.8F, 0.76F, 2.1F},
        {54F, 2.0F, 0.80F, 1.4F},
    };

    private record BellNote(long atTick, float volume, float pitch, float resonate) {}

    private static final Map<UUID, Deque<BellNote>> BELL_NOTES = new HashMap<>();
    /** 施放者（及其友军）在天罚撞击坑全过程内免受爆炸 / 火焰 / 岩浆 / 卡方伤害。 */
    private static final Map<UUID, Long> METEOR_SHIELD = new HashMap<>();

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

        // 1.5) 天罚撞击坑：施放者与其友军在撞击全过程免受爆炸 / 火焰 / 岩浆 / 卡方伤害
        if (event.getSource().is(DamageTypeTags.IS_EXPLOSION)
            || event.getSource().is(DamageTypeTags.IS_FIRE)
            || event.getSource().is(DamageTypes.LAVA)
            || event.getSource().is(DamageTypes.IN_WALL)) {
            for (Map.Entry<UUID, Long> shield : METEOR_SHIELD.entrySet()) {
                if (shield.getValue() > now && TwinTerrorEvents.isFriendlyTo(shield.getKey(), victim)) {
                    return true;
                }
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

    /** 格挡成功：完全免伤，攻击者 10 秒龙刃和鸣，全技能冷却 5 秒（末地石减半），并召唤天罚撞击坑。 */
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

        // 天罚撞击坑：砸向攻击者所在位置（无明确位置时砸向身前 30 格）
        double tx, tz;
        if (attacker != null) {
            tx = attacker.getX();
            tz = attacker.getZ();
        } else {
            Vec3 look = defender.getLookAngle();
            tx = defender.getX() + look.x * 30.0D;
            tz = defender.getZ() + look.z * 30.0D;
        }
        // 天罚撞击坑：直接在攻击者所在位置落地成坑
        spawnImpactCrater(level, defender.getUUID(), tx, tz, now);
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
     * 右键释放前劈（第一版手感）：前方 / 左斜前（±30°）/ 右斜前 三道岩浆地刺瞬间拔地而起，
     * 中段高、两端略低（最高 10 格，各延伸 10 格），逐格贴合地表；
     * 前方 ±35°、半径 8 格扇形一次结算 40 点龙族伤害（主场黑曜石 ×1.5）。
     * 仅在空气 / 可替换方块处放置，绝不破坏周围方块；3 秒后原样还原。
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

        // 朝向直接取玩家真实视线水平投影，转身后永远在身前生成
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

        // 三道地刺瞬间成型：0° / ±30° 三列，中段高、两端略低，最高 10 格
        float yawRad = yaw * ((float) Math.PI / 180.0F);
        int centerY = Mth.floor(player.getY());
        for (int lane = -1; lane <= 1; lane++) {
            float angle = yawRad + lane * (float) (Math.PI / 6.0D);
            double dx = -Mth.sin(angle);
            double dz = -Mth.cos(angle);
            for (int step = 1; step <= SPIKE_STEPS; step++) {
                int x = Mth.floor(player.getX() + dx * step);
                int z = Mth.floor(player.getZ() + dz * step);
                int baseY = findSpikeBaseY(level, x, centerY, z);
                if (baseY == Integer.MIN_VALUE) continue;
                double curve = Math.sin((step / (double) SPIKE_STEPS) * Math.PI);
                int height = Math.max(2, Math.min(SPIKE_MAX_HEIGHT,
                    2 + (int) (curve * 7.0D) + level.getRandom().nextInt(3)));
                for (int h = 0; h < height; h++) {
                    BlockPos pos = new BlockPos(x, baseY + h, z);
                    if (pos.getY() > level.getMaxY() - 2) break;
                    BlockState prev = level.getBlockState(pos);
                    if (!prev.isAir() && !prev.canBeReplaced()) break;
                    if (prev.hasBlockEntity() || prev.is(Blocks.BEDROCK) || prev.is(Blocks.BARRIER)) break;
                    if (spike.original.containsKey(pos)) continue;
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
                }
            }
        }

        // 前方 ±35°、半径 8 格扇形一次结算 40 点龙族伤害（主场黑曜石 ×1.5）
        AABB sectorBox = new AABB(
            player.getX() - SPIKE_SECTOR_RADIUS - 1.0D, player.getY() - 4.0D, player.getZ() - SPIKE_SECTOR_RADIUS - 1.0D,
            player.getX() + SPIKE_SECTOR_RADIUS + 1.0D, player.getY() + 4.0D, player.getZ() + SPIKE_SECTOR_RADIUS + 1.0D);
        float base = SPIKE_SECTOR_DAMAGE * (hasObsidianHome(player) ? HOME_DAMAGE_MULTIPLIER : 1.0F);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, sectorBox)) {
            if (target == player || !target.isAlive()) continue;
            if (TwinTerrorEvents.isFriendlyTo(player.getUUID(), target)) continue;
            Vec3 to = new Vec3(target.getX() - player.getX(), 0.0D, target.getZ() - player.getZ());
            double len = to.length();
            if (len > SPIKE_SECTOR_RADIUS || len < 1.0E-4D) continue;
            if (to.normalize().dot(forward) < SPIKE_SECTOR_COS) continue;
            extraHit(level, target, TwinTerrorEvents.dragonDamageSource(level, null, player),
                TwinTerrorEvents.dragonDamageFor(target, base));
        }

        // 第一版粒子：一簇火焰 + 电光一次成型，不再逐段喷涌（对设备性能友好）
        Vec3 fx = player.getEyePosition().add(forward.scale(3.0D)).add(0.0D, -0.8D, 0.0D);
        level.sendParticles(ParticleTypes.FLAME, fx.x, fx.y, fx.z,
            64, 3.5D, 2.0D, 3.5D, 0.06D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, fx.x, fx.y, fx.z,
            24, 2.0D, 1.5D, 2.0D, 0.02D);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.PLAYERS, 1.0F, 0.5F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.9F, 0.75F);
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
        double reach = SPIKE_STEPS + 5.0D;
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
     * 上半截化为可见的浮空岩浆块实体缓慢上飘（零掉落、零碰撞、超预算均匀抽样控制实体数），
     * 下半截保留 0.5 秒，到时连同全部浮空块一起炸没并只清除地刺。
     */
    private static void performCleave(ServerLevel level, Player player, MagmaSpike spike, long now) {
        PENDING_CLEAVE.remove(player.getUUID());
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

    /** 血量归零瞬间拦下死亡：格式化裁世之刃走专属死亡回归，普通裁世之刃引爆绑定龙晶复活。 */
    public static boolean onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        UUID uuid = player.getUUID();

        // 0) 格式化裁世之刃：不消耗耐久/资源，享有普通全部复活效果 + 终结周围生物 + 100×100×50 大爆炸
        if (player.getMainHandItem().is(EndReverie.FORMATTED_CLEAVE_BLADE.get())
            || player.getOffhandItem().is(EndReverie.FORMATTED_CLEAVE_BLADE.get())) {
            applyReviveCore(level, player, now);
            FormattedCleaveEvents.onFormattedDeathRevival(player, level, now);
            EndReverie.logInfo("[FormattedBlade] refuse-death triggered for " + uuid);
            return true;
        }

        ItemStack stack = player.getMainHandItem();
        net.minecraft.world.InteractionHand hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        if (!stack.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) {
            stack = player.getOffhandItem();
            hand = net.minecraft.world.InteractionHand.OFF_HAND;
        }
        if (!stack.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return false;
        int crystals = FinalOchreThunderBladeItem.getCrystals(stack);
        if (crystals <= 0) return false;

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

        // 2) 公共复活效果：回 50% 最大生命 + 2 秒绝对无敌 + 全套增益 + 长回荡复活钟声
        applyReviveCore(level, player, now);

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

    /**
     * 拒死回归的公共复活效果（普通裁世之刃与格式化裁世之刃共用）：
     * 回 50% 最大生命、2 秒绝对无敌、3 分钟 10 点黄血/力量 III/抗性 I、
     * 30 秒生命恢复、30 秒左键必双触发，以及 5 记长回荡复活钟声（首响 5.2 压过爆炸）。
     */
    public static void applyReviveCore(ServerLevel level, Player player, long now) {
        UUID uuid = player.getUUID();
        Vec3 c = player.position();
        // 复活钟声：首响压过爆炸声（5.2 > 爆炸 4.0），随后 4 记回声绵延 3 秒以上
        level.playSound(null, c.x, c.y, c.z,
            SoundEvents.BELL_BLOCK, REVIVE_BELL_SOURCE, REVIVE_BELL_VOLUME, REVIVE_BELL_PITCH);
        level.playSound(null, c.x, c.y, c.z,
            SoundEvents.BELL_RESONATE, REVIVE_BELL_SOURCE, 3.8F, 0.80F);
        Deque<BellNote> notes = new ArrayDeque<>();
        for (float[] e : REVIVE_BELL_ECHOES) {
            notes.add(new BellNote(now + (long) e[0], e[1], e[2], e[3]));
        }
        BELL_NOTES.put(uuid, notes);

        // 回 50% 最大生命 + 2 秒绝对无敌 + 全套增益
        player.setHealth(player.getMaxHealth() * REVIVE_HEALTH_FRACTION);
        player.invulnerableTime = Math.max(player.invulnerableTime, REVIVE_INVULN_TICKS);
        REVIVE_INVULN.put(uuid, now + REVIVE_INVULN_TICKS);
        grantReviveBuffs(player, now);
        REVIVE_DOUBLE.put(uuid, now + REVIVE_DOUBLE_TICKS);
        REVIVED_UNTIL.put(uuid, now + REVIVE_BUFF_TICKS);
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

        // 复活钟声回声：按队列依次补响（音量递减、音高微升），让钟鸣绵长回荡
        Deque<BellNote> bellNotes = BELL_NOTES.get(uuid);
        if (bellNotes != null) {
            while (!bellNotes.isEmpty() && now >= bellNotes.peek().atTick()) {
                BellNote note = bellNotes.poll();
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BELL_BLOCK, REVIVE_BELL_SOURCE, note.volume(), note.pitch());
                if (note.resonate() > 0F) {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BELL_RESONATE, REVIVE_BELL_SOURCE,
                        note.resonate(), note.pitch() + 0.12F);
                }
            }
            if (bellNotes.isEmpty()) BELL_NOTES.remove(uuid);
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
            BELL_NOTES.entrySet().removeIf(e -> e.getValue().isEmpty()
                || e.getValue().peekLast().atTick() < now - 200L);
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

    // ==================== 天罚撞击坑（格挡完毕即落地成坑：震荡 + 岩浆尖刺地形，无坠落演出） ====================

    /**
     * 一次撞击坑生成任务：中心 20×20 浅坑（岩浆熔渣 + 环形山缘）+ 放射状倾斜错落岩浆尖刺，
     * 一直蔓延到 200×200。方块铺设分 tick 推进（中心坑每 tick 60 列、尖刺每 tick 240 格），
     * 冲击震荡同步进行 5.5 秒；全部结束后解除施放者免伤。
     */
    private static final class CraterField {
        final UUID ownerId;
        final net.minecraft.resources.ResourceKey<Level> dimension;
        final double cx;
        final double cz;
        final List<long[]> bowl = new ArrayList<>();            // {packed xz, depth}（depth 0 = 环形山缘）
        int bowlDone = 0;
        final java.util.ArrayDeque<BlockPos> spikes = new java.util.ArrayDeque<>();
        int waveTick = 0;

        CraterField(UUID ownerId, net.minecraft.resources.ResourceKey<Level> dimension,
                    double cx, double cz) {
            this.ownerId = ownerId;
            this.dimension = dimension;
            this.cx = cx;
            this.cz = cz;
        }
    }

    private static final List<CraterField> CRATERS = new ArrayList<>();

    /** 天罚撞击坑：攻击者所在位置直接落地——震撼爆炸 + 冲击震荡 + 撞击坑尖刺地形 + 范围内 200 点伤害。 */
    private static void spawnImpactCrater(ServerLevel level, UUID ownerId, double tx, double tz, long now) {
        if (CRATERS.size() >= METEOR_MAX_CONCURRENT) return;
        Player owner = level.getPlayerByUUID(ownerId);
        int surfaceY = meteorSurfaceY(level, Mth.floor(tx), Mth.floor(tz));

        // 巨大无比的爆炸声：三层叠爆（超低音重炮 + 主爆 + 滚雷龙吼），数个区块外都能听见
        level.playSound(null, tx, surfaceY + 2.0D, tz,
            SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 12.0F, 0.42F);
        level.playSound(null, tx, surfaceY + 2.0D, tz,
            SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 9.0F, 0.28F);
        level.playSound(null, tx, surfaceY + 2.0D, tz,
            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 6.0F, 0.55F);
        level.playSound(null, tx, surfaceY + 2.0D, tz,
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 4.0F, 0.5F);

        // 强光与爆炸火光：整片天穹都被照亮
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, tx, surfaceY + 3.0D, tz,
            28, 20.0D, 6.0D, 20.0D, 0.0D);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFF),
            tx, surfaceY + 6.0D, tz, 24, 16.0D, 4.0D, 16.0D, 0.0D);
        level.sendParticles(ParticleTypes.LAVA, tx, surfaceY + 4.0D, tz,
            100, 24.0D, 5.0D, 24.0D, 0.2D);
        level.sendParticles(ParticleTypes.FLAME, tx, surfaceY + 5.0D, tz,
            160, 22.0D, 6.0D, 22.0D, 0.06D);

        // 中心真实大爆炸：冲击 + 破坏 + 实体伤害（施放者与友军由免伤表豁免）
        level.explode(owner, tx, surfaceY + 2.0D, tz, 8.0F, false,
            Level.ExplosionInteraction.BLOCK);

        // 范围内（200×200）除玩家外的所有生物一律受到 200 点伤害
        AABB field = new AABB(tx - CRATER_RADIUS, surfaceY - 8.0D, tz - CRATER_RADIUS,
            tx + CRATER_RADIUS, surfaceY + CRATER_MAX_SPIKE_LENGTH + 8.0D, tz + CRATER_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, field)) {
            if (target instanceof Player || !target.isAlive()) continue;
            target.hurt(level.damageSources().magic(), CRATER_DAMAGE);
        }

        buildCraterField(level, ownerId, tx, tz, now);
        METEOR_SHIELD.put(ownerId, now + METEOR_SHIELD_TICKS);
    }

    /** 预生成撞击坑任务：中心浅坑列 + 放射状倾斜尖刺逐格队列（错落排列，最长 100 格）。 */
    private static void buildCraterField(ServerLevel level, UUID ownerId,
                                         double cx, double cz, long now) {
        CraterField field = new CraterField(ownerId, level.dimension(), cx, cz);
        RandomSource rng = level.getRandom();

        // 中心 20×20 浅坑：不规则边缘（体素噪声毛刺）、由心向外变浅；depth 0 的外圈作环形山缘
        for (int dx = -CRATER_BOWL_RADIUS - 2; dx <= CRATER_BOWL_RADIUS + 2; dx++) {
            for (int dz = -CRATER_BOWL_RADIUS - 2; dz <= CRATER_BOWL_RADIUS + 2; dz++) {
                int x = Mth.floor(cx) + dx;
                int z = Mth.floor(cz) + dz;
                double dist = Math.sqrt(dx * dx + dz * dz);
                double rEff = CRATER_BOWL_RADIUS * (0.86D + 0.14D * (meteorNoise(x, z, 101) + 1) / 2.0D);
                if (dist > rEff + 2.0D) continue;
                double q = Math.min(1.0D, dist / rEff);
                int depth = (int) Math.round(CRATER_BOWL_MAX_DEPTH * (1.0D - q * q)) + meteorNoise(x, z, 202);
                depth = Mth.clamp(depth, 0, CRATER_BOWL_MAX_DEPTH);
                field.bowl.add(new long[]{((long) x << 32) | (z & 0xFFFFFFFFL), depth});
            }
        }

        // 放射状倾斜尖刺：36 条轮辐、每条 2~4 根，倒向外侧、错落排列，最长 100 格
        for (int ray = 0; ray < CRATER_RAYS; ray++) {
            double baseAngle = Math.PI * 2.0D * ray / CRATER_RAYS + (rng.nextDouble() - 0.5D) * 0.4D;
            int count = 2 + rng.nextInt(3);
            for (int s = 0; s < count; s++) {
                double rad = 14.0D + rng.nextDouble() * (CRATER_RADIUS - 18.0D);
                double angle = baseAngle + (rng.nextDouble() - 0.5D) * 0.6D;
                double bx = cx + Math.cos(angle) * rad;
                double bz = cz + Math.sin(angle) * rad;
                int len = (int) (10.0D + rng.nextDouble() * Math.min(CRATER_MAX_SPIKE_LENGTH, rad * 1.1D));
                double tilt = 0.4D + rng.nextDouble() * 0.8D;   // 每升高 1 格倒向外侧的格数
                double ux = Math.cos(angle) * tilt;
                double uz = Math.sin(angle) * tilt;
                double fx = bx;
                double fz = bz;
                double fy = meteorSurfaceY(level, Mth.floor(bx), Mth.floor(bz));
                for (int i = 0; i < len; i++) {
                    fx += ux;
                    fz += uz;
                    fy += 1.0D;
                    int py = Mth.floor(fy);
                    if (py > level.getMaxY() - 2) break;
                    field.spikes.add(new BlockPos(Mth.floor(fx), py, Mth.floor(fz)));
                    // 根部偶尔加粗成簇，错落更像尖刺丛
                    if (i < len / 3 && rng.nextFloat() < 0.30F) {
                        field.spikes.add(new BlockPos(Mth.floor(fx) + (rng.nextBoolean() ? 1 : -1), py, Mth.floor(fz)));
                    }
                    if (rng.nextFloat() < 0.06F) {
                        field.spikes.add(new BlockPos(Mth.floor(fx), py + 1, Mth.floor(fz)));
                    }
                }
            }
        }

        CRATERS.add(field);
    }

    /** 单个撞击坑的分 tick 推进：中心坑列 → 尖刺逐格铺设 → 冲击震荡，全部结束后解除免伤。 */
    private static void tickCrater(ServerLevel level, CraterField crater) {
        RandomSource rng = level.getRandom();
        int minY = level.getMinY() + 2;

        // 中心浅坑：每 tick 挖 60 列；坑底岩浆熔渣不规则分布，外圈隆起环形山缘
        int budget = CRATER_BOWL_COLUMNS_PER_TICK;
        while (budget-- > 0 && crater.bowlDone < crater.bowl.size()) {
            long[] col = crater.bowl.get(crater.bowlDone++);
            int x = (int) (col[0] >> 32);
            int z = (int) col[0];
            int depth = (int) col[1];
            if (depth >= 1) {
                int top = meteorSurfaceY(level, x, z) - 1;
                int bottom = Math.max(minY, top - depth);
                for (int y = top; y >= bottom; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState st = level.getBlockState(pos);
                    if (st.isAir() || st.getBlock() == Blocks.BEDROCK) continue;
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                if (rng.nextFloat() < 0.30F && level.getBlockState(new BlockPos(x, bottom, z)).isAir()) {
                    level.setBlock(new BlockPos(x, bottom, z), Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
                }
            } else {
                int top = meteorSurfaceY(level, x, z);
                int h = 1 + rng.nextInt(3);
                for (int k = 0; k < h; k++) {
                    BlockPos pos = new BlockPos(x, top + k, z);
                    BlockState st = level.getBlockState(pos);
                    if (!st.isAir() && !st.canBeReplaced()) break;
                    float roll = rng.nextFloat();
                    Block blk = roll < 0.12F ? Blocks.MAGMA_BLOCK
                        : (roll < 0.55F ? Blocks.STONE : Blocks.ANDESITE);
                    level.setBlock(pos, blk.defaultBlockState(), 2);
                }
            }
        }

        // 斜尖刺逐格铺设：只在空气 / 可替换位置放置，绝不破坏地形
        int spikeBudget = CRATER_SPIKE_BLOCKS_PER_TICK;
        while (spikeBudget-- > 0 && !crater.spikes.isEmpty()) {
            BlockPos pos = crater.spikes.poll();
            BlockState st = level.getBlockState(pos);
            if (!st.isAir() && !st.canBeReplaced()) continue;
            if (st.hasBlockEntity() || st.is(Blocks.BEDROCK)) continue;
            level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
        }

        // 冲击震荡：5.5 秒连环无破坏爆炸环 + 尘暴冲击圈 + 闷雷余震
        if (crater.waveTick < METEOR_SHOCKWAVE_TICKS) {
            Player owner = level.getPlayerByUUID(crater.ownerId);
            double ringR = Math.min(18.0D + crater.waveTick * 2.2D, CRATER_RADIUS + 18.0D);
            for (int k = 0; k < METEOR_SHOCKWAVES_PER_TICK; k++) {
                double a = rng.nextDouble() * Math.PI * 2.0D;
                double rr = ringR * (0.75D + rng.nextDouble() * 0.5D);
                double x = crater.cx + Math.cos(a) * rr;
                double z = crater.cz + Math.sin(a) * rr;
                int y = meteorSurfaceY(level, Mth.floor(x), Mth.floor(z)) + 1;
                level.explode(owner, x, y, z, 4.0F, false, Level.ExplosionInteraction.NONE);
                level.sendParticles(ParticleTypes.EXPLOSION, x, y + 1.0D, z,
                    2, 2.0D, 2.0D, 2.0D, 0.0D);
            }
            if (crater.waveTick % 8 == 0) {
                for (int k = 0; k < 48; k++) {
                    double a = Math.PI * 2.0D * k / 48;
                    double x = crater.cx + Math.cos(a) * ringR;
                    double z = crater.cz + Math.sin(a) * ringR;
                    int y = meteorSurfaceY(level, Mth.floor(x), Mth.floor(z)) + 1;
                    level.sendParticles(ParticleTypes.POOF, x, y, z, 2, 0.6D, 0.8D, 0.6D, 0.05D);
                }
                level.playSound(null, crater.cx,
                    meteorSurfaceY(level, Mth.floor(crater.cx), Mth.floor(crater.cz)) + 2.0D, crater.cz,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 6.0F,
                    0.5F + rng.nextFloat() * 0.2F);
            }
            crater.waveTick++;
        }
    }

    /**
     * 落点真实地表：返回最上方可站立空气层的 Y。
     * 下界等有基岩天花板的维度会跳过屋顶向下找真实地面。
     */
    static int meteorSurfaceY(ServerLevel level, int x, int z) {
        int h = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        if (h > level.getMinY() && level.getBlockState(new BlockPos(x, h, z)).is(Blocks.BEDROCK)) {
            for (int y = h - 1; y > level.getMinY(); y--) {
                BlockState st = level.getBlockState(new BlockPos(x, y, z));
                if (!st.isAir() && !st.is(Blocks.BEDROCK)) {
                    return y + 1;
                }
            }
        }
        return h + 1;
    }

    /** 确定性体素噪声：-1 / 0 / 1（撞击坑毛刺与岩浆分布）。 */
    static int meteorNoise(int a, int b, int salt) {
        int h = a * 374761393 + b * 668265263 + salt * 1274126177;
        h = (h ^ (h >>> 13)) * 1103515245;
        h ^= (h >>> 16);
        return (Math.abs(h) % 3) - 1;
    }

    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        Level level = event.level();
        if (level.isClientSide()) return;
        ServerLevel server = (ServerLevel) level;
        long now = server.getGameTime();
        // 每 10 秒兜底扫一次异常遗留的浮空碎块（正常流程由爆炸当场清理）
        if ((now % 200L) == 0L) sweepOrphanFloaters(server);

        // 天罚撞击坑免伤表兜底清理（坑体铺设/震荡由 tickCrater 自行推进）
        if ((now % 200L) == 0L) METEOR_SHIELD.entrySet().removeIf(e -> e.getValue() < now - 400L);

        // 天罚撞击坑：中心坑 / 尖刺分 tick 铺设 + 冲击震荡；全部结束后解除免伤
        for (int i = CRATERS.size() - 1; i >= 0; i--) {
            CraterField crater = CRATERS.get(i);
            if (!crater.dimension.equals(server.dimension())) continue;
            tickCrater(server, crater);
            if (crater.bowlDone >= crater.bowl.size() && crater.spikes.isEmpty()
                && crater.waveTick >= METEOR_SHOCKWAVE_TICKS) {
                if (crater.ownerId != null) METEOR_SHIELD.remove(crater.ownerId);
                CRATERS.remove(i);
            }
        }

        // 腰斩 0.5 秒后爆炸 / 3 秒自然还原
        for (int i = SPIKES.size() - 1; i >= 0; i--) {
            MagmaSpike spike = SPIKES.get(i);
            // 地刺只在创建它的维度伤害/爆炸，避免跨维度重复推进
            if (!spike.dimension.equals(server.dimension())) continue;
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
