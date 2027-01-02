package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 格式化裁世之刃（创造武器）：面板 20 点虚空伤害，全部机制在服务端权威结算。
 *
 * <p><b>左键命中（50 / 50）</b>：
 * <ul>
 *   <li><b>雷暴</b>：以命中点为中心、半径 16 格内锁定敌人，100 tick（5 秒）内每 tick 落 1 道
 *       共计 100 道闪电（纯视觉闪电实体 + 12 点电系直击），没有敌人时随机劈在周围地面。</li>
 *   <li><b>龙息</b>：以命中点为中心燃起 15×15 的龙息火海，持续 10 秒，每秒对范围内敌人造成
 *       50 点龙族伤害（约 1.5 倍对非龙族），施放者与友军免伤。</li>
 * </ul>
 *
 * <p><b>右键·峡谷裂痕</b>：沿玩家面朝方向在身前劈开一条 30×1000×50 的峡谷（宽 30、长 1000、深 50，
 * 蜿蜒、中途宽窄深浅起伏、V 形陡壁与阶梯状边缘），分 tick 向前推进（每 tick 推进 4 格），
 * 只清自然方块，不动机 bedrock / 屏障 / 命令方块 / 传送门等防护方块；
 * 裂痕扫过的生物（施放者与友军除外，含其他玩家）一律秒杀，死亡播报「XXX 归于尘埃」。
 *
 * <p><b>左键·天裂雷暴</b>：裂痕挖成后再次左键（手持本剑）→ 天空被斩开一道炽白豁口，
 * 整整 5 秒（100 tick）里闪电从豁口沿整条峡谷疯狂连劈：每 tick 8 道、合计 800 道闪电
 * 密集铺满峡谷全长与谷底（纯视觉闪电实体 + 落点附近 15 点电系伤害，同 tick 同目标只结算一次），
 * 全程伴随滚雷与电光尘屑。
 *
 * <p><b>死亡回归</b>（由 {@link FinalBladeEvents#onLivingDeath} 转入）：不消耗耐久、不消耗任何资源，
 * 享有普通裁世之刃死亡回归的全部效果（{@link FinalBladeEvents#applyReviveCore}），额外：
 * 直接终结周围 100×100×50 内所有生物（自身除外），引发 100×100×50 的 TNT 式大爆炸
 * （队列化原版爆炸，分 5 秒完成），爆炸后在弹坑表面按终焉龙晶的方式随机填充
 * 黑曜石 / 哭泣的黑曜石 / 末地石（含随机隆起的结晶尖刺）。
 */
public final class FormattedCleaveEvents {

    private FormattedCleaveEvents() {}

    // ==================== 数值常量 ====================
    /** 面板与实体基础伤害：20 点虚空伤害（把表现空间留给雷暴 / 龙息 / 裂痕技能）。 */
    public static final float BLADE_BASE_DAMAGE = 20.0F;

    /** 雷暴：5 秒 100 道闪电。 */
    public static final int STORM_DURATION_TICKS = 100;
    public static final int STORM_BOLTS = 100;
    public static final float STORM_BOLT_DAMAGE = 12.0F;        // 电系
    public static final double STORM_RADIUS = 16.0D;

    /** 龙息：15×15 区域、10 秒、每秒 50 点龙族伤害。 */
    public static final double BREATH_HALF = 7.5D;
    public static final int BREATH_DURATION_TICKS = 200;
    public static final int BREATH_HIT_INTERVAL = 20;
    public static final float BREATH_DAMAGE = 50.0F;

    /** 峡谷裂痕：宽 30 × 长 1000 × 深 50。 */
    public static final int CANYON_LENGTH = 1000;
    public static final int CANYON_MAX_HALF_WIDTH = 15;
    public static final int CANYON_MAX_DEPTH = 50;
    public static final int CANYON_STEPS_PER_TICK = 4;          // 约 250 tick（12.5 秒）劈完全程
    public static final int CANYON_START_OFFSET = 4;            // 身前 4 格起劈

    /** 天裂雷暴：劈成裂痕后再次左键 → 闪电灌满整条峡谷连劈 5 秒（合计 800 道）。 */
    public static final int CANYON_STORM_TICKS = 100;
    public static final int CANYON_STORM_BOLTS_PER_TICK = 8;    // 8 × 100 = 800 道
    public static final float CANYON_STORM_BOLT_DAMAGE = 15.0F; // 电系
    public static final double CANYON_STORM_HIT_RADIUS = 4.0D;   // 落点水平判定半径
    /** 右键裂痕碰到实体：直接秒杀（虚拟虚空伤害）。 */
    public static final float CANYON_CLEAVE_KILL_DAMAGE = 1_000_000.0F;

    /** 右键冷却与同时存在的裂痕上限。 */
    public static final int COOLDOWN_TICKS = 400;               // 20 秒
    public static final int MAX_ACTIVE_CANYONS = 2;

    /** 死亡回归大爆炸：100×100×50。 */
    public static final int MEGA_HALF = 50;                     // 水平 ±50 → 100×100
    public static final int MEGA_V_HALF = 25;                   // 垂直 ±25 → 50
    public static final int MEGA_TICKS = 100;                   // 5 秒队列化爆炸
    public static final int MEGA_BLASTS_PER_TICK = 2;
    public static final float MEGA_BLAST_POWER = 4.2F;
    public static final float MEGA_OPENING_POWER = 8.0F;
    public static final int MEGA_FILL_TICKS = 52;
    public static final int MEGA_FILL_COLUMNS_PER_TICK = 200;
    public static final float MEGA_FILL_CHANCE = 0.62F;
    public static final float MEGA_FILL_SPIKE_CHANCE = 0.30F;
    public static final int MEGA_FILL_SPIKE_HEIGHT = 2;
    public static final float MEGA_KILL_DAMAGE = 1_000_000.0F;

    // ==================== 运行状态 ====================
    private static final class ThunderStorm {
        final UUID owner;
        final ResourceKey<Level> dim;
        final double cx, cy, cz;
        final long start;
        int boltsDone;

        ThunderStorm(UUID owner, ResourceKey<Level> dim, double cx, double cy, double cz, long start) {
            this.owner = owner;
            this.dim = dim;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.start = start;
        }
    }

    private static final class BreathField {
        final UUID owner;
        final ResourceKey<Level> dim;
        final double cx, cy, cz;
        final long start;
        int hitsDone;

        BreathField(UUID owner, ResourceKey<Level> dim, double cx, double cy, double cz, long start) {
            this.owner = owner;
            this.dim = dim;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.start = start;
        }
    }

    private static final class Canyon {
        final UUID owner;
        final ResourceKey<Level> dim;
        final double originX, originZ;
        final double dirX, dirZ, rightX, rightZ;
        final long startTick;
        int step;
        int stormTick = -1;     // <0 未触发天裂雷暴

        Canyon(UUID owner, ResourceKey<Level> dim, double originX, double originZ,
               double dirX, double dirZ, long startTick) {
            this.owner = owner;
            this.dim = dim;
            this.originX = originX;
            this.originZ = originZ;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.rightX = -dirZ;
            this.rightZ = dirX;
            this.startTick = startTick;
        }
    }

    private static final class MegaBlast {
        final UUID owner;
        final ResourceKey<Level> dim;
        final double cx, cy, cz;
        final long start;
        int tick;
        int fillDone;

        MegaBlast(UUID owner, ResourceKey<Level> dim, double cx, double cy, double cz, long start) {
            this.owner = owner;
            this.dim = dim;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.start = start;
        }
    }

    private static final List<ThunderStorm> STORMS = new ArrayList<>();
    private static final List<BreathField> BREATHS = new ArrayList<>();
    private static final List<Canyon> CANYONS = new ArrayList<>();
    private static final List<MegaBlast> MEGA_BLASTS = new ArrayList<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    /** 大爆炸全过程内自身免伤（防止被自己召唤的连环爆炸或爆炸余波伤到）。 */
    private static final Map<UUID, Long> MEGA_SHIELD = new HashMap<>();
    /** 防止本类内部追加伤害（虚空/电系/龙族）再次触发手持判定。 */
    private static final ThreadLocal<Boolean> IN_HANDLER = ThreadLocal.withInitial(() -> false);

    // ==================== 左键命中：20 虚空 + 50/50 雷暴 / 龙息 ====================

    public static boolean onLivingHurt(LivingHurtEvent event) {
        if (IN_HANDLER.get()) return false;
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();

        // 0) 大爆炸期间施放者自身完全免伤
        if (MEGA_SHIELD.getOrDefault(victim.getUUID(), 0L) > now) return true;

        // 1) 只处理玩家用格式化裁世之刃的近战直击
        Entity direct = event.getSource().getDirectEntity();
        Entity owner = event.getSource().getEntity();
        if (!(direct instanceof Player player) || owner != player) return false;
        if (event.getSource().is(DamageTypeTags.IS_PROJECTILE)) return false;
        if (!player.getMainHandItem().is(EndReverie.FORMATTED_CLEAVE_BLADE.get())) return false;
        if (victim == player || TwinTerrorEvents.isFriendlyTo(player.getUUID(), victim)) return false;

        // 2) 20 点虚空伤害：原版近战伤害清零，改由专属 void 伤害源结算
        event.setAmount(0.0F);
        Vec3 at = victim.position();
        hurtNow(level, victim, voidSource(level, player), BLADE_BASE_DAMAGE);

        // 3) 50% 雷暴 / 50% 龙息
        if (level.getRandom().nextBoolean()) {
            startThunderStorm(level, player, at, now);
        } else {
            startBreathField(level, player, at, now);
        }
        return false;
    }

    private static void startThunderStorm(ServerLevel level, Player owner, Vec3 at, long now) {
        STORMS.add(new ThunderStorm(owner.getUUID(), level.dimension(), at.x, at.y, at.z, now));
        level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER,
            SoundSource.PLAYERS, 3.6F, 0.6F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 1.0D, at.z,
            2, 0.6D, 0.8D, 0.6D, 0.0D);
    }

    private static void startBreathField(ServerLevel level, Player owner, Vec3 at, long now) {
        BREATHS.add(new BreathField(owner.getUUID(), level.dimension(), at.x, at.y, at.z, now));
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDER_DRAGON_GROWL,
            SoundSource.PLAYERS, 2.6F, 0.7F);
    }

    // ==================== 右键：30×1000×50 峡谷裂痕 ====================

    /** 右键入口（服务端）：从玩家身前起，沿当前面朝方向劈开一条 30 宽 × 1000 长 × 50 深的峡谷。 */
    public static void tryRightClick(Player player, ItemStack stack) {
        if (!stack.is(EndReverie.FORMATTED_CLEAVE_BLADE.get())) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        UUID uuid = player.getUUID();

        Long cd = COOLDOWN.get(uuid);
        if (cd != null && cd > now) return;
        for (Canyon c : CANYONS) {
            if (c.owner.equals(uuid)) return;   // 自己同时只保留一条
        }
        if (CANYONS.size() >= MAX_ACTIVE_CANYONS) return;

        // 水平前向：取视线水平投影（与终焉之刃一致，杜绝 Z 符号反了朝身后生成）
        Vec3 look = player.getLookAngle();
        double dx = look.x, dz = look.z;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4D) {
            float yaw = player.getYRot();
            dx = -Math.sin(Math.toRadians(yaw));
            dz = Math.cos(Math.toRadians(yaw));
            len = 1.0D;
        }
        dx /= len;
        dz /= len;

        double ox = player.getX() + dx * CANYON_START_OFFSET;
        double oz = player.getZ() + dz * CANYON_START_OFFSET;
        CANYONS.add(new Canyon(uuid, level.dimension(), ox, oz, dx, dz, now));
        COOLDOWN.put(uuid, now + COOLDOWN_TICKS);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 2.4F, 0.55F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 2.4F, 0.8F);
    }

    /** 左键请求（服务端）：裂痕已劈成且尚未引发雷暴时，在天上斩开豁口、召来灌满峡谷的连劈闪电。 */
    public static void onIgniteRequest(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        for (Canyon c : CANYONS) {
            if (!c.owner.equals(player.getUUID()) || !c.dim.equals(level.dimension())) continue;
            if (c.step < CANYON_LENGTH || c.stormTick >= 0) continue;
            c.stormTick = 0;
            return;
        }
    }

    // ==================== tick 驱动 ====================

    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        Level level = event.level();
        if (level.isClientSide()) return;
        ServerLevel server = (ServerLevel) level;
        long now = server.getGameTime();
        tickStorms(server, now);
        tickBreaths(server, now);
        tickCanyons(server, now);
        tickMegaBlasts(server, now);
        if ((now % 200L) == 0L) {
            COOLDOWN.entrySet().removeIf(e -> e.getValue() < now - 400L);
            MEGA_SHIELD.entrySet().removeIf(e -> e.getValue() < now - 200L);
        }
    }

    // ---------- 雷暴 ----------

    private static void tickStorms(ServerLevel level, long now) {
        for (int i = STORMS.size() - 1; i >= 0; i--) {
            ThunderStorm s = STORMS.get(i);
            if (!s.dim.equals(level.dimension())) continue;
            long elapsed = now - s.start;
            if (elapsed >= STORM_DURATION_TICKS || s.boltsDone >= STORM_BOLTS) {
                STORMS.remove(i);
                continue;
            }
            while (s.boltsDone <= elapsed && s.boltsDone < STORM_BOLTS) {
                strikeStormBolt(level, s);
                s.boltsDone++;
            }
        }
    }

    private static void strikeStormBolt(ServerLevel level, ThunderStorm s) {
        RandomSource rng = level.getRandom();
        double r = STORM_RADIUS;
        AABB box = new AABB(s.cx - r, s.cy - 10.0D, s.cz - r,
            s.cx + r, s.cy + 14.0D, s.cz + r);
        List<LivingEntity> cands = level.getEntitiesOfClass(LivingEntity.class, box,
            e -> e.isAlive() && !e.isSpectator()
                && !TwinTerrorEvents.isFriendlyTo(s.owner, e));
        LivingEntity target = null;
        double tx, ty, tz;
        if (!cands.isEmpty()) {
            target = cands.get(rng.nextInt(cands.size()));
            tx = target.getX();
            ty = target.getY();
            tz = target.getZ();
        } else {
            double a = rng.nextDouble() * Math.PI * 2.0D;
            double rad = rng.nextDouble() * r;
            tx = s.cx + Math.cos(a) * rad;
            tz = s.cz + Math.sin(a) * rad;
            ty = level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(tx), Mth.floor(tz));
        }
        LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level);
        bolt.setPos(tx, ty, tz);
        bolt.setVisualOnly(true);
        bolt.getPersistentData().putBoolean(FinalBladeEvents.LIGHTNING_TAG, true);
        level.addFreshEntity(bolt);

        if (target != null) {
            Player owner = level.getPlayerByUUID(s.owner);
            hurtNow(level, target, electricSource(level, owner), STORM_BOLT_DAMAGE);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, tx, ty + 1.0D, tz,
            10, 0.5D, 1.0D, 0.5D, 0.05D);
        level.playSound(null, tx, ty, tz, SoundEvents.LIGHTNING_BOLT_THUNDER,
            SoundSource.PLAYERS, 0.9F, 1.15F + rng.nextFloat() * 0.3F);
    }

    // ---------- 龙息 ----------

    private static void tickBreaths(ServerLevel level, long now) {
        for (int i = BREATHS.size() - 1; i >= 0; i--) {
            BreathField b = BREATHS.get(i);
            if (!b.dim.equals(level.dimension())) continue;
            long elapsed = now - b.start;
            if (elapsed >= BREATH_DURATION_TICKS) {
                BREATHS.remove(i);
                continue;
            }
            RandomSource rng = level.getRandom();
            // 龙息雾团 + 火苗
            for (int k = 0; k < 6; k++) {
                double x = b.cx + (rng.nextDouble() - 0.5D) * 15.0D;
                double z = b.cz + (rng.nextDouble() - 0.5D) * 15.0D;
                double y = b.cy + 0.3D + rng.nextDouble() * 4.5D;
                level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                    x, y, z, 1, 0.05D, 0.05D, 0.05D, 0.01D);
            }
            for (int k = 0; k < 3; k++) {
                double x = b.cx + (rng.nextDouble() - 0.5D) * 16.0D;
                double z = b.cz + (rng.nextDouble() - 0.5D) * 16.0D;
                level.sendParticles(ParticleTypes.FLAME, x, b.cy + 0.2D, z,
                    1, 0.1D, 0.4D, 0.1D, 0.01D);
            }
            // 每秒一次 50 点龙族伤害（施放者与友军免疫）
            if (elapsed % BREATH_HIT_INTERVAL == 0 && b.hitsDone < BREATH_DURATION_TICKS / BREATH_HIT_INTERVAL) {
                b.hitsDone++;
                AABB box = new AABB(b.cx - BREATH_HALF, b.cy - 3.0D, b.cz - BREATH_HALF,
                    b.cx + BREATH_HALF, b.cy + 6.0D, b.cz + BREATH_HALF);
                Player owner = level.getPlayerByUUID(b.owner);
                DamageSource src = TwinTerrorEvents.dragonDamageSource(level, owner, owner);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e.isAlive() && !e.isSpectator() && !TwinTerrorEvents.isFriendlyTo(b.owner, e))) {
                    hurtNow(level, e, src, TwinTerrorEvents.dragonDamageFor(e, BREATH_DAMAGE));
                }
                level.playSound(null, b.cx, b.cy, b.cz, SoundEvents.DRAGON_FIREBALL_EXPLODE,
                    SoundSource.PLAYERS, 1.4F, 0.8F);
            }
        }
    }

    // ---------- 峡谷裂痕 ----------

    private static void tickCanyons(ServerLevel level, long now) {
        for (int i = CANYONS.size() - 1; i >= 0; i--) {
            Canyon c = CANYONS.get(i);
            if (!c.dim.equals(level.dimension())) continue;
            // 超时（5 分钟）仍未触发雷暴的裂痕自动释放名额，避免长期占用并发上限
            if (c.stormTick < 0 && now - c.startTick > 6000L) {
                CANYONS.remove(i);
                continue;
            }
            // 1) 挖掘推进（裂痕扫过的实体一律秒杀）
            if (c.step < CANYON_LENGTH) {
                int from = c.step;
                int end = Math.min(CANYON_LENGTH, c.step + CANYON_STEPS_PER_TICK);
                killEntitiesOnSlices(level, c, from, end);
                for (; c.step < end; c.step++) {
                    carveCanyonSlice(level, c, c.step);
                }
            }
            // 2) 天裂雷暴：闪电灌满峡谷疯狂连劈 5 秒
            if (c.stormTick >= 0) {
                tickCanyonStorm(level, c, c.stormTick);
                c.stormTick++;
                if (c.stormTick >= CANYON_STORM_TICKS) {
                    clearItems(level, canyonBox(level, c));
                    CANYONS.remove(i);
                }
            }
        }
    }

    /**
     * 裂痕推进到第 from~to-1 个截面时，凡是身处这些截面峡谷轮廓内的生物（施放者与友军除外）
     * 都被裂痕直接碾过：立刻吃一发虚空秒杀伤害。
     */
    private static void killEntitiesOnSlices(ServerLevel level, Canyon c, int from, int to) {
        Player owner = level.getPlayerByUUID(c.owner);
    /** 这一段截面的粗包围盒：中心线 ± 最大摆幅 ± 谷宽，再留余量 */
        double x0 = canyonX(c, from, 0);
        double z0 = canyonZ(c, from, 0);
        double x1 = canyonX(c, to, 0);
        double z1 = canyonZ(c, to, 0);
        double pad = CANYON_MAX_HALF_WIDTH + 32.0D;
        AABB sweep = new AABB(
            Math.min(x0, x1) - pad, level.getMinY(), Math.min(z0, z1) - pad,
            Math.max(x0, x1) + pad, level.getMaxY(), Math.max(z0, z1) + pad);
        DamageSource killSrc = dustSource(level, owner);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, sweep,
                e -> e.isAlive() && !e.isSpectator())) {
            if (e == owner) continue;
            if (TwinTerrorEvents.isFriendlyTo(c.owner, e)) continue;
            // 投影到裂痕局部坐标：d 沿裂痕前进方向，u 为横截面横向偏移
            double rx = e.getX() - c.originX;
            double rz = e.getZ() - c.originZ;
            double d = rx * c.dirX + rz * c.dirZ;
            if (d < from - 1.0D || d > to + 1.0D) continue;
            int di = Mth.clamp((int) Math.round(d), 0, CANYON_LENGTH - 1);
            double u = rx * c.rightX + rz * c.rightZ - canyonCenterOffset(di);
            if (Math.abs(u) > canyonHalfWidth(di) + 1.0D) continue;
            // 纵向：从谷底（含 2 格余量）到原地表上方 4 格（含贴地/腾空）
            int bx = Mth.floor(e.getX()), bz = Mth.floor(e.getZ());
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
            int bottom = Math.max(level.getMinY() + 2, top - canyonDepth(di) - 2);
            if (e.getY() < bottom - 2.0D || e.getY() > top + 4.0D) continue;
            hurtNow(level, e, killSrc, CANYON_CLEAVE_KILL_DAMAGE);
        }
    }

    /** 中心线横向蜿蜒偏移（格）。 */
    private static double canyonCenterOffset(int d) {
        return 18.0D * Math.sin(d * 0.0055D) + 9.0D * Math.sin(d * 0.0173D + 1.7D);
    }

    /** 当前截面的半宽（4~15 → 宽 8~30）。 */
    private static int canyonHalfWidth(int d) {
        double v = 10.0D + 5.0D * Math.sin(d * 0.011D + 0.4D) + 2.0D * Math.sin(d * 0.031D + 2.2D);
        return Mth.clamp((int) Math.round(v), 4, CANYON_MAX_HALF_WIDTH);
    }

    /** 当前截面的最大深度（约 16~50）。 */
    private static int canyonDepth(int d) {
        double v = 34.0D + 14.0D * Math.sin(d * 0.008D + 2.1D) + 4.0D * Math.sin(d * 0.027D + 0.7D);
        return Mth.clamp((int) Math.round(v), 16, CANYON_MAX_DEPTH);
    }

    private static double canyonX(Canyon c, int d, int u) {
        return c.originX + c.dirX * d + c.rightX * (canyonCenterOffset(d) + u);
    }

    private static double canyonZ(Canyon c, int d, int u) {
        return c.originZ + c.dirZ * d + c.rightZ * (canyonCenterOffset(d) + u);
    }

    private static int hashNoise(int a, int b, int salt) {
        int h = a * 374761393 + b * 668265263 + salt * 1274126177;
        h = (h ^ (h >>> 13)) * 1103515245;
        h ^= (h >>> 16);
        return (Math.abs(h) % 3) - 1;   // -1 / 0 / 1
    }

    /** 挖出裂痕的第 d 个截面：V 形峡谷（中心最深，向两侧陡收），边缘带少量毛刺。 */
    private static void carveCanyonSlice(ServerLevel level, Canyon c, int d) {
        double lat = canyonCenterOffset(d);
        int hw = canyonHalfWidth(d);
        int maxDep = canyonDepth(d);
        int minY = level.getMinY() + 2;
        for (int u = -hw; u <= hw; u++) {
            double q = Math.abs(u) / (hw + 0.5D);
            double prof = 1.0D - Math.pow(q, 1.9D);
            int dep = (int) Math.round(maxDep * prof) + hashNoise(d, u, 11);
            if (dep < 1) continue;
            int x = Mth.floor(c.originX + c.dirX * d + c.rightX * (lat + u));
            int z = Mth.floor(c.originZ + c.dirZ * d + c.rightZ * (lat + u));
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            int bottom = Math.max(minY, top - dep);
            for (int y = top; y >= bottom; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) continue;
                if (isProtectedBlock(state.getBlock())) continue;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    private static boolean isProtectedBlock(Block block) {
        return block == Blocks.BEDROCK || block == Blocks.BARRIER
            || block == Blocks.COMMAND_BLOCK || block == Blocks.CHAIN_COMMAND_BLOCK
            || block == Blocks.REPEATING_COMMAND_BLOCK || block == Blocks.STRUCTURE_BLOCK
            || block == Blocks.JIGSAW || block == Blocks.STRUCTURE_VOID
            || block == Blocks.END_PORTAL || block == Blocks.END_PORTAL_FRAME
            || block == Blocks.END_GATEWAY || block == Blocks.NETHER_PORTAL;
    }

    /**
     * 天裂雷暴：第 0 tick 在整条裂痕上空划开一道炽白豁口，随后 100 tick（5 秒）内
     * 每 tick 在峡谷全长随机落 8 道闪电（合计 800 道）——从豁口直贯谷底，
     * 落点附近实体受 15 点电系伤害（同一 tick 同一目标只结算一次），全程滚雷不断。
     */
    private static void tickCanyonStorm(ServerLevel level, Canyon c, int t) {
        RandomSource rng = level.getRandom();
        Player owner = level.getPlayerByUUID(c.owner);

        if (t == 0) {
            double mx = c.originX + c.dirX * 500.0D;
            double mz = c.originZ + c.dirZ * 500.0D;
            int my = level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(mx), Mth.floor(mz));
            level.playSound(null, mx, my, mz, SoundEvents.LIGHTNING_BOLT_THUNDER,
                SoundSource.PLAYERS, 4.0F, 0.62F);
            level.playSound(null, mx, my, mz, SoundEvents.ENDER_DRAGON_GROWL,
                SoundSource.PLAYERS, 3.0F, 0.5F);
            // 天空被斩开的豁口：沿整条裂痕上方划出一道炽白裂线 + 电光
            for (int d = 0; d < CANYON_LENGTH; d += 20) {
                double x = canyonX(c, d, 0);
                double z = canyonZ(c, d, 0);
                int s2 = level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(x), Mth.floor(z));
                level.sendParticles(ParticleTypes.END_ROD, x, s2 + 46.0D, z,
                    3, 2.5D, 0.15D, 2.5D, 0.02D);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, s2 + 46.0D, z,
                    2, 1.2D, 0.1D, 1.2D, 0.02D);
            }
        }

        // 同一 tick 同一目标只吃一次落雷伤害
        java.util.Set<UUID> struck = new java.util.HashSet<>();
        for (int i = 0; i < CANYON_STORM_BOLTS_PER_TICK; i++) {
            int d = rng.nextInt(CANYON_LENGTH);
            int hw = canyonHalfWidth(d);
            int u = rng.nextInt(hw * 2 + 1) - hw;
            double x = canyonX(c, d, u);
            double z = canyonZ(c, d, u);
            int surf = level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(x), Mth.floor(z));

            LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level);
            bolt.setPos(x, surf, z);
            bolt.setVisualOnly(true);
            bolt.getPersistentData().putBoolean(FinalBladeEvents.LIGHTNING_TAG, true);
            level.addFreshEntity(bolt);

            double r = CANYON_STORM_HIT_RADIUS;
            AABB box = new AABB(x - r, surf - 8.0D, z - r, x + r, surf + 10.0D, z + r);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && !e.isSpectator() && !TwinTerrorEvents.isFriendlyTo(c.owner, e))) {
                if (struck.add(e.getUUID())) {
                    hurtNow(level, e, electricSource(level, owner), CANYON_STORM_BOLT_DAMAGE);
                }
            }
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, surf + 1.0D, z,
                8, 0.6D, 1.2D, 0.6D, 0.06D);
            level.sendParticles(ParticleTypes.END_ROD, x, surf + 14.0D, z,
                4, 0.4D, 6.0D, 0.4D, 0.02D);
        }

        // 滚雷：每 tick 2 记，位置沿峡谷随机，音高抖动
        for (int i = 0; i < 2; i++) {
            int d = rng.nextInt(CANYON_LENGTH);
            double x = canyonX(c, d, 0);
            double z = canyonZ(c, d, 0);
            int surf = level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(x), Mth.floor(z));
            level.playSound(null, x, surf, z, SoundEvents.LIGHTNING_BOLT_THUNDER,
                SoundSource.PLAYERS, 1.8F, 0.85F + rng.nextFloat() * 0.4F);
        }
        if ((t & 1) == 0) {
            clearItems(level, canyonBox(level, c));
        }
    }

    private static AABB canyonBox(ServerLevel level, Canyon c) {
        double ex = c.originX + c.dirX * CANYON_LENGTH;
        double ez = c.originZ + c.dirZ * CANYON_LENGTH;
        double minX = Math.min(c.originX, ex) - 60.0D;
        double maxX = Math.max(c.originX, ex) + 60.0D;
        double minZ = Math.min(c.originZ, ez) - 60.0D;
        double maxZ = Math.max(c.originZ, ez) + 60.0D;
        return new AABB(minX, level.getMinY(), minZ, maxX, level.getMaxY(), maxZ);
    }

    // ==================== 格式化死亡回归：终结生物 + 100×100×50 大爆炸 + 龙晶式填充 ====================

    /**
     * 由 {@link FinalBladeEvents#onLivingDeath} 在格式化裁世之刃触发拒死回归时调用：
     * 普通回归效果已由调用方施加（{@link FinalBladeEvents#applyReviveCore}）。
     */
    public static void onFormattedDeathRevival(Player player, ServerLevel level, long now) {
        Vec3 c = player.position();
        UUID uuid = player.getUUID();

        // 1) 直接终结周围所有生物（100×100×50 范围，自身除外）
        AABB killBox = new AABB(
            c.x - MEGA_HALF, c.y - MEGA_V_HALF, c.z - MEGA_HALF,
            c.x + MEGA_HALF, c.y + MEGA_V_HALF, c.z + MEGA_HALF);
        DamageSource killSrc = voidSource(level, player);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, killBox, LivingEntity::isAlive)) {
            if (e == player) continue;
            if (e instanceof Player p && p.isSpectator()) continue;
            hurtNow(level, e, killSrc, MEGA_KILL_DAMAGE);
        }

        // 2) 大爆炸全过程自身免伤
        MEGA_SHIELD.put(uuid, now + 100L + MEGA_TICKS + MEGA_FILL_TICKS + 60L);

        // 3) 起爆：开场大字报音效 + 首发大冲击波 + 队列化 TNT 连环爆炸
        MEGA_BLASTS.add(new MegaBlast(uuid, level.dimension(), c.x, c.y, c.z, now));
        level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE,
            SoundSource.BLOCKS, 4.0F, 0.55F);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER,
            SoundSource.PLAYERS, 3.2F, 0.75F);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.ENDER_DRAGON_GROWL,
            SoundSource.PLAYERS, 3.0F, 0.5F);
        level.explode(player, c.x, c.y, c.z, MEGA_OPENING_POWER, false, Level.ExplosionInteraction.BLOCK);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1.0D, c.z,
            12, 6.0D, 4.0D, 6.0D, 0.0D);
    }

    private static void tickMegaBlasts(ServerLevel level, long now) {
        for (int i = MEGA_BLASTS.size() - 1; i >= 0; i--) {
            MegaBlast m = MEGA_BLASTS.get(i);
            if (!m.dim.equals(level.dimension())) continue;

            if (m.tick < MEGA_TICKS) {
                RandomSource rng = level.getRandom();
                for (int k = 0; k < MEGA_BLASTS_PER_TICK; k++) {
                    double x = m.cx + (rng.nextDouble() * 2.0D - 1.0D) * MEGA_HALF;
                    double z = m.cz + (rng.nextDouble() * 2.0D - 1.0D) * MEGA_HALF;
                    double y = m.cy + (rng.nextDouble() * 2.0D - 1.0D) * MEGA_V_HALF;
                    level.explode(null, x, y, z, MEGA_BLAST_POWER, false, Level.ExplosionInteraction.BLOCK);
                }
                if ((m.tick & 3) == 0) {
                    clearItems(level, megaBox(level, m));
                }
                m.tick++;
                // 大爆炸全程把施放者自身的受击无敌拉满（与 MEGA_SHIELD 双保险）
                Player owner = level.getPlayerByUUID(m.owner);
                if (owner != null && owner.isAlive()) {
                    owner.invulnerableTime = Math.max(owner.invulnerableTime, 20);
                }
                continue;
            }

            // 4) 终焉龙晶式填充：弹坑表面随机铺黑曜石 / 哭泣的黑曜石 / 末地石（含随机尖刺）
            int half = MEGA_HALF;
            int width = half * 2 + 1;
            int totalCols = width * width;
            int end = Math.min(totalCols, m.fillDone + MEGA_FILL_COLUMNS_PER_TICK);
            int baseX = Mth.floor(m.cx) - half;
            int baseZ = Mth.floor(m.cz) - half;
            int baseY = Mth.floor(m.cy);
            for (; m.fillDone < end; m.fillDone++) {
                int x = baseX + (m.fillDone % width);
                int z = baseZ + (m.fillDone / width);
                fillMegaColumn(level, x, z, baseY);
            }
            if (m.fillDone >= totalCols) {
                clearItems(level, megaBox(level, m));
                MEGA_BLASTS.remove(i);
            }
        }
    }

    private static AABB megaBox(ServerLevel level, MegaBlast m) {
        return new AABB(
            m.cx - MEGA_HALF - 4.0D, m.cy - MEGA_V_HALF - 4.0D, m.cz - MEGA_HALF - 4.0D,
            m.cx + MEGA_HALF + 4.0D, m.cy + MEGA_V_HALF + 4.0D, m.cz + MEGA_HALF + 4.0D);
    }

    private static void fillMegaColumn(ServerLevel level, int x, int z, int baseY) {
        int fromY = Math.min(level.getMaxY() - 2, baseY + 2);
        int floor = EndDragonCrystalBlast.surfaceBelow(level, x, z, fromY);
        if (floor < baseY - (MEGA_V_HALF + 26) || floor > fromY + 1) return;
        RandomSource rng = level.getRandom();
        if (rng.nextFloat() > MEGA_FILL_CHANCE) return;
        BlockPos base = new BlockPos(x, floor, z);
        BlockState cur = level.getBlockState(base);
        if (!cur.isAir() && !cur.canBeReplaced()) return;
        Block blk = EndDragonCrystalSpec.ROOT_BLOCKS.get(
            rng.nextInt(EndDragonCrystalSpec.ROOT_BLOCKS.size()));
        level.setBlock(base, blk.defaultBlockState(), 2);
        if (rng.nextFloat() < MEGA_FILL_SPIKE_CHANCE) {
            for (int h = 1; h <= MEGA_FILL_SPIKE_HEIGHT; h++) {
                BlockPos up = base.above(h);
                if (up.getY() > level.getMaxY() - 1) break;
                BlockState us = level.getBlockState(up);
                if (!us.isAir() && !us.canBeReplaced()) break;
                level.setBlock(up, blk.defaultBlockState(), 2);
            }
        }
    }

    // ==================== 通用辅助 ====================

    private static void clearItems(ServerLevel level, AABB box) {
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (it.isAlive()) it.discard();
        }
    }

    private static DamageSource voidSource(ServerLevel level, @Nullable Entity attacker) {
        return new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(EndReverie.VOID_DAMAGE_TYPE),
            null, attacker);
    }

    private static DamageSource electricSource(ServerLevel level, @Nullable Entity attacker) {
        return new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(EndReverie.ELECTRIC_DAMAGE),
            null, attacker);
    }

    /** 裂痕碾杀伤害源：死亡播报固定为「XXX 归于尘埃」。 */
    private static DamageSource dustSource(ServerLevel level, @Nullable Entity attacker) {
        return new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(EndReverie.CLEAVE_DUST_DAMAGE),
            null, attacker);
    }

    /** 立即结算一次伤害（临时清零受击无敌帧），并屏蔽本类监听器重入。 */
    private static void hurtNow(ServerLevel level, LivingEntity target, DamageSource source, float amount) {
        if (!target.isAlive()) return;
        int prev = target.invulnerableTime;
        target.invulnerableTime = 0;
        IN_HANDLER.set(true);
        try {
            target.hurtServer(level, source, amount);
        } finally {
            target.invulnerableTime = prev;
            IN_HANDLER.set(false);
        }
    }
}
