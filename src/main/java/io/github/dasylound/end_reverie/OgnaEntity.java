package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import com.mojang.serialization.Codec;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 海龙欧格娜·古希法路莎：远海巨兽，4 倍体积模型 {@link OgnaModel}（约 55 格长、40 格高、原点在头颈下方附近）。
 *
 * 数值：500 血 / 32 攻 / 0.6 移速 / 0.3 攻速 / 100 追踪 / 10 护甲 / 1.0 击退抗性。
 * 将所有非海洋生物（不在 {@link EntityTypeTags#AQUATIC} 内，并排除溺尸；另与图洛美罗互为敌对）视作敌对目标，
 * 同等仇恨就近攻击；仇恨距离以龙身包围盒为基准（模型极大，用脚底原点会漏掉贴身猎物）。
 * 自然生成在远海，任意两只水平间隔不小于 {@link OgnaRegistry#MIN_SPACING} 格。
 *
 * 移动、索敌、攻击全部在本类 tick 内直接驱动（不走 GoalSelector / MoveControl），
 * 每次 tick 直接写入速度矢量：巡航深度取「自身所在列海床之上 0.6 格」与「海面下 36 格」的较高者，
 * 龙身下段真正沉入水中而不是浮在水面上；撞击海床 / 浅滩时自动上浮越障并贴近岸上猎物。
 *
 * 四种攻击随机释放：
 * 1. 俯首张嘴撕咬（头颈组整体俯首 + 下颚开合，前方范围伤害并击碎方块）；
 * 2. 转身抬尾拍下（腹尾组高举猛拍，后方/周围范围伤害与强击退）；
 * 3. 蓄力吐出有毒水炮（12 倍雪球 {@link OgnaWaterCannon}，命中实体或方块爆炸）；
 * 4. 昂首长嚎掀起巨浪（前方生成 30~40 格长的水方块带推进，破坏方块、伤害碰到的生物，攻击结束/中止/死亡/读档均清除）。
 *
 * 攻击只在存在存活目标且至少有一招的真实有效范围够得到它时才起手；够不到就继续游过去，
 * 攻击过程中目标死亡、逃出范围或消失会立即中止（不空放、不留水）。
 */
public class OgnaEntity extends PathfinderMob {

    private static final EntityDataAccessor<Integer> DATA_ATTACK_STATE =
        SynchedEntityData.defineId(OgnaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
        SynchedEntityData.defineId(OgnaEntity.class, EntityDataSerializers.INT);

    private static final int BITE_DURATION = 34;
    private static final int TAIL_DURATION = 38;
    private static final int CANNON_DURATION = 46;
    private static final int WAVE_DURATION = 60;
    private static final int ATTACK_INTERVAL = 67; // 攻速 0.3 ≈ 3.3 秒一次

    /** 普通猎物由龙身向外 100 格内锁定并追击；海怪图洛美罗对等 100 格 */
    private static final double PREY_RANGE = 100.0D;
    private static final double TULOMERO_RANGE = 100.0D;
    /**
     * 龙身实际模型包围盒（4 倍模型逐 cube 实测，相对实体原点、以龙自身朝向为基准）：
     * 前向 -44.4（尾尖）~ +15.6（吻端）、侧向 -1.45 ~ +3.45、高度 +4.1 ~ +43.0。
     * 侧向区间为模型横向加宽 1.4 倍（{@code OgnaModel.WIDTH_SCALE}）后的数值，
     * 加宽前为 -0.5 ~ +2.5（中心线偏 +1.0 格）。
     */
    private static final double BODY_MIN_FORWARD = -44.5D;
    private static final double BODY_MAX_FORWARD = 15.6D;
    private static final double BODY_MIN_LATERAL = -1.5D;
    private static final double BODY_MAX_LATERAL = 3.5D;
    private static final double BODY_MIN_UP = 4.1D;
    private static final double BODY_MAX_UP = 43.0D;
    /** 头颈枢轴与嘴部锚点（head_neck 局部模型单位）：锚点取张开的上下颚前端咬合处，随头颈俯仰绕枢轴转动 */
    private static final double PIVOT_X = -45.0D, PIVOT_Y = -25.0D, PIVOT_Z = 3.0D;
    private static final double MOUTH_REL_X = 103.5D, MOUTH_REL_Y = -100.0D, MOUTH_REL_Z = -0.0156D;
    /**
     * bb_main：T(-27.9375 - WIDEN_SHIFT_X, -22.1875, 2.0625) * Ry(+90°) * S(4.0, 4.0, 4.0*WIDTH_SCALE)，
     * 即模型 4 倍放大并让头部朝实体正前方；WIDTH_SCALE 为 {@code OgnaModel.WIDTH_SCALE}（横向加宽 1.4 倍），
     * WIDEN_SHIFT_X = PIVOT_Z * 4 * (WIDTH_SCALE - 1) 用于抵消加宽引起的侧向中线偏移。
     */
    private static final double BB_OFFSET_X = -27.9375D, BB_OFFSET_Y = -22.1875D, BB_OFFSET_Z = 2.0625D;
    private static final double BB_SCALE = 4.0D;
    private static final double BB_WIDTH_SCALE = 1.4D;
    private static final double BB_WIDEN_SHIFT_X = PIVOT_Z * BB_SCALE * (BB_WIDTH_SCALE - 1.0D);
    /**
     * 巡航时原点压到海面下方 36 格（受海床限制）：模型高度 +4.1 ~ +43.0 格，
     * 这样常态躯干与颈项基本沉入海中，仅背脊随游动起伏露出水面，攻击昂首时才抬出水面。
     */
    private static final double CRUISE_DROP = 36.0D;

    /** 清场后的平静冷却（20 秒）：期间绝不重新索敌或放招，给出明确的停手窗口 */
    private static final int PEACE_COOLDOWN_TICKS = 400;
    /** 进攻激活态：检索范围内存在可猎物时开启；清空后立即转入平静态并禁止一切技能 */
    private boolean combatActive = false;
    private int peaceCooldown = 0;
    private int attackCooldown = 50;
    private int stateTicks = 0;
    private int lastAttack = 0;
    private boolean attackHitDone = false;
    private int cannonFired = 0;
    private int waveStarted = 0;

    // 巡游
    private int wanderTicks = 0;
    private double wanderX = 0.0D, wanderZ = 0.0D;
    // 撞滩时临时上浮量
    private double lift = 0.0D;

    // 巨浪状态（仅服务端）：记录本次巨浪铺设过的水方块位置及其原始方块状态，结束时按原状恢复
    private final Map<BlockPos, BlockState> wavePlaced = new HashMap<>();
    private int waveTraveled = 0;
    private int waveLength = 36;
    private Vec3 waveDirection = Vec3.ZERO;
    private double waveX = 0.0D, waveY = 0.0D, waveZ = 0.0D;

    public OgnaEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 500.0D)
            .add(Attributes.ATTACK_DAMAGE, 32.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.6D)
            .add(Attributes.ATTACK_SPEED, 0.3D)
            .add(Attributes.FOLLOW_RANGE, 100.0D)
            .add(Attributes.ARMOR, 10.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ATTACK_STATE, 0);
        builder.define(DATA_STATE_TICKS, 0);
    }

    /** 移动 / 索敌 / 攻击全部由 tick() 直接驱动，不注册 Goal，避免 GoalSelector 评估节奏与标志位冲突 */
    @Override
    protected void registerGoals() {
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false; // 2000 格间隔的远海巨兽常驻
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 1;
    }

    /** 远海自然生成规则：水深 ≥16、远离陆地、与任意同类水平间隔 ≥2000 格 */
    public static boolean checkOgnaSpawnRules(EntityType<OgnaEntity> type,
                                              net.minecraft.world.level.ServerLevelAccessor level,
                                              EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (reason != EntitySpawnReason.NATURAL) return true;
        if (!isOpenDeepSea(level, pos, 16)) return false;
        if (level instanceof ServerLevel serverLevel) {
            return OgnaRegistry.hasSpacing(serverLevel, pos.getX(), pos.getZ());
        }
        return true;
    }

    /** 判断是否为远海：水深至少 minDepth 格，且周围 32 格内没有干燥陆地列。
     *  对 ServerLevel：采样邻域（x±32 → 5×5 区块）必须全部已加载，绝不在主线程触发同步区块加载。 */
    public static boolean isOpenDeepSea(net.minecraft.world.level.ServerLevelAccessor level,
                                        BlockPos pos, int minDepth) {
        // 狐猫优化版补丁：周围区块未加载时直接放弃本次生成判定，杜绝主线程同步加载区块卡顿
        if (level instanceof net.minecraft.server.level.ServerLevel server
            && !OgnaChunkGuard.areaLoaded(server, pos)) {
            return false;
        }
        for (int y = pos.getY(); y < pos.getY() + minDepth && y < level.getHeight(); y++) {
            if (!level.getFluidState(pos.atY(y)).is(FluidTags.WATER)) return false;
        }
        int sea = level.getSeaLevel();
        for (int dx = -32; dx <= 32; dx += 16) {
            for (int dz = -32; dz <= 32; dz += 16) {
                if (isDryLandColumn(level, pos.getX() + dx, pos.getZ() + dz, sea)) return false;
            }
        }
        return true;
    }

    /** 仅内存查询：x±32 采样范围覆盖的 5×5 区块是否全部已加载（不触发加载/生成） */
    private static boolean isSearchAreaLoaded(ServerLevel level, int x, int z) {
        int cx = x >> 4;
        int cz = z >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!level.hasChunk(cx + dx, cz + dz)) return false;
            }
        }
        return true;
    }

    private static boolean isDryLandColumn(net.minecraft.world.level.ServerLevelAccessor level,
                                           int x, int z, int seaLevel) {
        if (!level.hasChunk(x >> 4, z >> 4)) return false;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = seaLevel + 2; y >= seaLevel - 6; y--) {
            BlockState state = level.getBlockState(cursor.set(x, y, z));
            if (!state.getFluidState().isEmpty()) return false;
            if (state.is(BlockTags.ICE)) continue;
            if (state.blocksMotion()) return true;
        }
        return false;
    }

    /** 不可破坏的方块（巨浪与水炮避让） */
    public static boolean isIndestructible(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.BEDROCK) || state.is(Blocks.BARRIER)
            || state.is(Blocks.COMMAND_BLOCK) || state.is(Blocks.CHAIN_COMMAND_BLOCK)
            || state.is(Blocks.REPEATING_COMMAND_BLOCK)
            || state.is(Blocks.STRUCTURE_BLOCK) || state.is(Blocks.JIGSAW)
            || state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.END_PORTAL)
            || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.LIGHT)
            || state.hasBlockEntity();
    }

    // ==================== 客户端动画状态 ====================

    public int getAttackState() {
        return this.entityData.get(DATA_ATTACK_STATE);
    }

    public float getAnimTick(float partialTick) {
        int state = getAttackState();
        if (state == 0) {
            // 待机：用实体总 tick 驱动缓慢起伏，避免固定小常数导致静止僵直
            return this.tickCount + partialTick;
        }
        int ticks = this.entityData.get(DATA_STATE_TICKS);
        return Mth.clamp(getDuration(state) - ticks + partialTick, 0.0F, (float) getDuration(state));
    }

    // ==================== 索敌 ====================

    /** 猎物类型规则：非海洋生物全部敌对，但排除溺尸；另与图洛美罗互为敌对；创造/旁观玩家不敌对 */
    public boolean isPreyType(LivingEntity living) {
        if (living == null || living == this || !living.isAlive()) return false;
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        // 海洋庇佑：未被激怒的玩家不是海龙目标
        if (living instanceof Player player && OceanPactEvents.isProtected(player, this)) return false;
        if (living instanceof net.minecraft.world.entity.decoration.ArmorStand) return false;
        if (living.getType() == EndReverie.OGNA.get()) return false;
        // 溺尸虽不在 AQUATIC 标签内，但属于水中亡灵，海龙不对其索敌或造成伤害
        if (living.getType() == EntityType.DROWNED) return false;
        if (living.getType() == EndReverie.TULOMERO.get()) return true;
        return !living.getType().is(EntityTypeTags.AQUATIC);
    }

    private double rangeOf(LivingEntity living) {
        return living.getType() == EndReverie.TULOMERO.get() ? TULOMERO_RANGE : PREY_RANGE;
    }

    /**
     * 目标到「沿龙身朝向的长条模型包围盒」的最近距离（而非脚底原点或粗略方盒）。
     * 4 倍海龙是一条 60 格长、约 3 格粗、高约 40 格的蛇形身躯：尾部在原身后方 44 格，
     * 只有按真实朝向与尺寸量距，尾部/头前方的猎物才不会被漏检，侧向也不会虚胖到 50 格。
     */
    public double distanceToBody(LivingEntity living) {
        double dx = living.getX() - this.getX();
        double dz = living.getZ() - this.getZ();
        double ty = living.getY() + living.getBbHeight() * 0.5D - this.getY();
        float yaw = this.getYRot() * Mth.DEG_TO_RAD;
        double sinY = Mth.sin(yaw), cosY = Mth.cos(yaw);
        // 前向 (-sin, cos)，右向 (cos, sin)
        double forward = dx * (-sinY) + dz * cosY;
        double lateral = dx * cosY + dz * sinY;
        double df = Math.max(0.0D, Math.max(BODY_MIN_FORWARD - forward, forward - BODY_MAX_FORWARD));
        double dl = Math.max(0.0D, Math.max(BODY_MIN_LATERAL - lateral, lateral - BODY_MAX_LATERAL));
        double du = Math.max(0.0D, Math.max(BODY_MIN_UP - ty, ty - BODY_MAX_UP));
        return Math.sqrt(df * df + dl * dl + du * du);
    }

    /** 目标类型符合且处于仇恨范围内 */
    public boolean canPreyOn(LivingEntity living) {
        return this.isPreyType(living) && this.distanceToBody(living) <= this.rangeOf(living);
    }

    /** 攻击起手与持续的严格校验：必须是真实存活、符合猎物规则且仍在仇恨范围内的目标，杜绝无敌人时放招 */
    private boolean isValidAttackTarget(LivingEntity living) {
        return living != null && living.isAlive() && !living.isDeadOrDying() && this.canPreyOn(living);
    }

    /** 扫描龙身周围所有可猎物；有 current 时只在明显更近（至少近 4 格）时返回新目标 */
    private LivingEntity findNearestPrey(LivingEntity current) {
        double scan = TULOMERO_RANGE + 48.0D;
        AABB box = new AABB(getX(), getY(), getZ(), getX(), getY(), getZ())
            .inflate(scan, scan + BODY_MAX_UP, scan);
        LivingEntity best = null;
        double bestDist = current == null ? Double.MAX_VALUE : this.distanceToBody(current) - 4.0D;
        for (LivingEntity living : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (living == current || !this.isPreyType(living)) continue;
            double d = this.distanceToBody(living);
            if (d > this.rangeOf(living) || d >= bestDist) continue;
            best = living;
            bestDist = d;
        }
        return best;
    }

    /** 水平朝向（仅 yaw） */
    private Vec3 forward() {
        float yaw = this.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0D, Mth.cos(yaw));
    }

    /**
     * 当前头颈组俯仰角（与 {@link OgnaModel#setupAnim} 同一套公式、同一正计时相位，
     * 并包含待机起伏；服务端用于换算嘴部锚点，保证蓄力粒子与水炮从口中而非颈间发出）。
     */
    private float currentHeadRot() {
        int state = this.getAttackState();
        float phase = state == 0
            ? (float) this.tickCount
            : Mth.clamp((float) this.stateTicks, 0.0F, (float) getDuration(state));
        float idle = Mth.sin(phase * OgnaModel.IDLE_FREQ) * OgnaModel.IDLE_HEAD_AMP;
        return idle + switch (state) {
            case 1 -> {
                float t = phase / 34.0F;
                float bite = t < 0.42F ? Mth.sin(t / 0.42F * ((float) Math.PI * 0.5F))
                    : Math.max(0.0F, 1.0F - (t - 0.42F) / 0.58F);
                // 模型 zRot 正角使头颈下俯（嘴部降低），与 OgnaModel.setupAnim 一致
                yield bite * 0.75F;
            }
            case 2 -> {
                float t = phase / 38.0F;
                float lift = t < 0.55F ? Mth.sin(t / 0.55F * ((float) Math.PI * 0.5F))
                    : 1.0F - (t - 0.55F) / 0.45F;
                yield -lift * 0.15F;
            }
            case 3 -> {
                float t = phase / 46.0F;
                yield Mth.sin(t * ((float) Math.PI * 0.5F)) * 0.30F;
            }
            case 4 -> {
                float t = phase / 60.0F;
                yield Mth.sin(t * (float) Math.PI) * 0.48F;
            }
            default -> 0.0F;
        };
    }

    /**
     * 嘴部世界坐标：按模型真实层级换算（头颈绕枢轴俯仰 → bb_main 4 倍缩放 + 绕 Y +90° → 实体 yaw），
     * 保证水炮 / 蓄力粒子从张开的口中喷出，而不是从颈部上方冒出。
     */
    private Vec3 mouthPos() {
        return this.mouthPos(this.currentHeadRot());
    }

    /** 按指定头颈俯仰角计算嘴部世界坐标（用于按招式峰值姿态估算有效射程） */
    private Vec3 mouthPos(float headRot) {
        double c = Math.cos(headRot), s = Math.sin(headRot);
        double rx = MOUTH_REL_X * c - MOUTH_REL_Y * s;
        double ry = MOUTH_REL_X * s + MOUTH_REL_Y * c;
        double qx = PIVOT_X + rx;
        double qy = PIVOT_Y + ry;
        double qz = PIVOT_Z + MOUTH_REL_Z;
        double wx = BB_OFFSET_X - BB_WIDEN_SHIFT_X + BB_SCALE * BB_WIDTH_SCALE * qz;
        double wy = BB_OFFSET_Y + BB_SCALE * qy;
        double wz = BB_OFFSET_Z + BB_SCALE * (-qx);
        double lx = -wx / 16.0D;
        double lz = wz / 16.0D;
        double up = -wy / 16.0D + 1.501D;
        float yaw = this.getYRot() * Mth.DEG_TO_RAD;
        double sinY = Math.sin(yaw), cosY = Math.cos(yaw);
        double ox = -lx * cosY + lz * sinY;
        double oz = -lx * sinY - lz * cosY;
        return new Vec3(this.getX() + ox, this.getY() + up, this.getZ() + oz);
    }

    /** 目标碰撞箱中心，用于范围伤害的判定中心 */
    private static Vec3 centerOf(LivingEntity living) {
        return new Vec3(living.getX(), living.getY() + living.getBbHeight() * 0.5D, living.getZ());
    }

    /** 尾部拍击中心（与 {@link #tickAttack} 的尾拍判定一致） */
    private Vec3 tailPos() {
        Vec3 fwd = this.forward();
        return this.position().add(-fwd.x * 32.0D, 17.0D, -fwd.z * 32.0D);
    }

    /**
     * 当前真实攻击范围够得到的招式集合；返回空集表示必须先游过去，不允许起手空放。
     * 索敌范围 100 格远大于单次攻击射程，这一层把「锁到了却打不到」拦在起手之前。
     */
    private List<Integer> attackPool(LivingEntity target) {
        List<Integer> pool = new ArrayList<>();
        double dx = target.getX() - this.getX(), dz = target.getZ() - this.getZ();
        double horiz = Math.hypot(dx, dz);
        // 必须先转正再出招：没面对目标时返回空池，让 steerAndSwim 全速转向 + 游近
        Vec3 fwd = this.forward();
        if (horiz > 1.0E-3D && (dx * fwd.x + dz * fwd.z) / horiz < 0.90D) {
            return pool;
        }
        Vec3 aim = centerOf(target);
        double slack = target.getBbWidth() * 0.5D + 2.0D;
        // 按每招峰值姿态的真实嘴部/尾部位置判定，去掉水平距离兜底，避免贴身却隔空挥咬
        double biteMouthDist = this.mouthPos(0.75F).distanceTo(aim);
        double cannonMouthDist = this.mouthPos(0.30F).distanceTo(aim);
        double tailDist = this.tailPos().distanceTo(aim);
        if (biteMouthDist <= 16.0D + slack) pool.add(1);                        // 俯首撕咬
        if (tailDist <= 16.0D + slack) pool.add(2);                             // 抬尾拍下
        if (horiz <= 38.0D && cannonMouthDist <= 48.0D) pool.add(3);            // 毒水炮
        if (horiz <= 32.0D && Math.abs(target.getY() - this.level().getSeaLevel()) <= 8.0D) pool.add(4); // 巨浪
        return pool;
    }

    private static float turnTowards(float current, float target, float maxStep) {
        float diff = Mth.wrapDegrees(target - current);
        if (diff > maxStep) diff = maxStep;
        if (diff < -maxStep) diff = -maxStep;
        return current + diff;
    }

    /**
     * 真正的海床顶面高度：从海平面下 3 格起向下找首个有碰撞的方块。
     * 忽略水面浮空平台（木板）与海草/海带，避免被平台抬高到水面漂浮。
     */
    private double seaFloorY(double x, double z) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x), bz = Mth.floor(z);
        int sea = this.level().getSeaLevel();
        // 所在列区块未加载时直接用默认巡航深度，绝不让 getBlockState 触发同步加载
        if (!this.level().hasChunk(bx >> 4, bz >> 4)) {
            return sea - 12.0D;
        }
        int minY = this.level().getMinY();
        for (int y = sea - 3, guard = 0; y >= minY && guard < 80; y--, guard++) {
            if (this.level().getBlockState(cursor.set(bx, y, bz)).blocksMotion()) {
                return y + 1.0D;
            }
        }
        return sea - 12.0D;
    }

    // ==================== 主循环：索敌 → 攻击 → 游动 ====================

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;

        // 1) 平静冷却期：清场后固定停手 20 秒，期间不索敌、不激活、不放招
        if (this.peaceCooldown > 0) {
            this.peaceCooldown--;
            if (this.getTarget() != null) this.setTarget(null);
        }

        // 2) 目标校验 + 每 10 tick 就近重选；目标死亡/丢失立即进入平静冷却，不再转头改锁旁边其他生物
        LivingEntity target = this.getTarget();
        boolean targetLost = false;
        if (target != null && !this.isValidAttackTarget(target)) {
            this.setTarget(null);
            target = null;
            targetLost = true;
        }
        if (targetLost && this.combatActive) {
            this.deactivateCombat("target lost");
        }
        if (this.peaceCooldown == 0 && (target == null || this.tickCount % 10 == 0)) {
            LivingEntity nearer = this.findNearestPrey(target);
            if (nearer != null) {
                if (target == null) {
                    EndReverie.logInfo("[Ogna] target locked: " + nearer.getType()
                        + " bodyDist=" + String.format("%.1f", this.distanceToBody(nearer))
                        + " targetPos=(" + String.format("%.1f", nearer.getX()) + ","
                        + String.format("%.1f", nearer.getY()) + "," + String.format("%.1f", nearer.getZ()) + ")");
                }
                this.setTarget(nearer);
                target = nearer;
            }
        }

        // 3) 显式进攻状态机：检索到敌人激活进攻；范围内清空后进入平静态 + 20 秒平静冷却
        if (target != null) {
            if (!this.combatActive) {
                this.combatActive = true;
                this.attackCooldown = Math.max(this.attackCooldown, 15);
                EndReverie.logInfo("[Ogna] combat ACTIVATED: " + target.getType()
                    + " at (" + String.format("%.1f", this.getX()) + ","
                    + String.format("%.1f", this.getY()) + "," + String.format("%.1f", this.getZ()) + ")");
            }
        } else if (this.combatActive) {
            this.deactivateCombat("no prey within " + (int) PREY_RANGE + " blocks");
        }

        // 3) 推进当前攻击；平静态 / 目标死亡 / 逃出范围 / 自身濒死时立即中止，绝不对空放招
        int state = this.getAttackState();
        if (state != 0) {
            if (!this.combatActive || !this.isValidAttackTarget(target) || this.isDeadOrDying()) {
                this.abortAttack(state);
                state = 0;
            } else {
                this.stateTicks++;
                this.entityData.set(DATA_STATE_TICKS, Math.max(0, getDuration(state) - this.stateTicks));
                this.tickAttack(state, target);
                if (this.stateTicks >= getDuration(state)) {
                    this.finishAttack(state);
                    state = 0;
                }
            }
        } else if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }

        // 4) 兜底：不在巨浪攻击中却残留水方块（中止 / 死亡 / 卸载 / 读档 / 状态异常）一律清除
        if ((state != 4 || this.isDeadOrDying()) && !this.wavePlaced.isEmpty()) {
            this.clearWave();
        }

        // 5) 起手：仅在进攻激活态、目标有效且至少一招真实射程够得到时放招；够不到就继续游过去
        if (state == 0 && this.combatActive && this.isValidAttackTarget(target) && this.attackCooldown <= 0
            && !this.isDeadOrDying()) {
            List<Integer> pool = this.attackPool(target);
            if (!pool.isEmpty()) {
                int choice = pool.get(this.random.nextInt(pool.size()));
                if (choice == this.lastAttack && pool.size() > 1 && this.random.nextInt(3) == 0) {
                    choice = pool.get(this.random.nextInt(pool.size()));
                }
                EndReverie.logInfo("[Ogna] attack state=" + choice + " target=" + target.getType()
                    + " bodyDist=" + String.format("%.1f", this.distanceToBody(target))
                    + " mouthDist=" + String.format("%.1f", this.mouthPos().distanceTo(centerOf(target)))
                    + " pool=" + pool + " pos=(" + String.format("%.1f", this.getX()) + ","
                    + String.format("%.1f", this.getY()) + "," + String.format("%.1f", this.getZ()) + ")");
                this.startAttack(choice);
                state = choice;
            }
        }

        this.steerAndSwim(target, state);
    }

    /** 退出进攻态：中止当前攻击、清除巨浪、进入 20 秒平静冷却，期间不索敌不放招 */
    private void deactivateCombat(String reason) {
        int active = this.getAttackState();
        if (active != 0) this.abortAttack(active);
        this.clearWave();
        this.combatActive = false;
        this.peaceCooldown = PEACE_COOLDOWN_TICKS;
        this.attackCooldown = 30;
        EndReverie.logInfo("[Ogna] combat DEACTIVATED (" + reason + ", peace "
            + (PEACE_COOLDOWN_TICKS / 20) + "s) at ("
            + String.format("%.1f", this.getX()) + ","
            + String.format("%.1f", this.getY()) + "," + String.format("%.1f", this.getZ()) + ")");
    }

    /** 供水炮判断发射者是否已离开进攻态（清场后残留水炮应提前消散） */
    public boolean isCombatActive() {
        return this.combatActive;
    }

    /** 转向 + 游动：直接写入速度矢量（追击 / 攻击时缓速贴近 / 无目标时远海巡游） */
    private void steerAndSwim(LivingEntity target, int state) {
        double px = this.getX(), py = this.getY(), pz = this.getZ();
        double wantX, wantZ, speed;
        boolean inRange = false;
        if (target != null) {
            wantX = target.getX();
            wantZ = target.getZ();
            inRange = !this.attackPool(target).isEmpty();
            // 未进入有效射程时全速游过去；出招期间也保持贴进，不再原地停滞
            speed = state == 0 ? (inRange ? 0.30D : 0.50D) : 0.22D;
        } else {
            boolean arrived = Math.abs(this.wanderX - px) < 6.0D && Math.abs(this.wanderZ - pz) < 6.0D;
            if (this.wanderTicks-- <= 0 || arrived) {
                this.wanderTicks = 160 + this.random.nextInt(160);
                double ang = this.random.nextDouble() * Math.PI * 2.0D;
                double len = 24.0D + this.random.nextDouble() * 40.0D;
                this.wanderX = px + Math.cos(ang) * len;
                this.wanderZ = pz + Math.sin(ang) * len;
            }
            wantX = this.wanderX;
            wantZ = this.wanderZ;
            speed = 0.16D;
        }

        double dx = wantX - px, dz = wantZ - pz;
        double hd = Math.sqrt(dx * dx + dz * dz);
        double vx = 0.0D, vz = 0.0D;
        if (hd > 1.0E-3D) {
            boolean close = target != null && hd < 3.0D;
            if (!close) {
                double v = Math.min(speed, hd * 0.08D);
                vx = dx / hd * v;
                vz = dz / hd * v;
            }
            if (target != null || hd > 1.5D) {
                float wantYaw = (float) (Mth.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
                this.setYRot(turnTowards(this.getYRot(), wantYaw, 14.0F));
                this.setYBodyRot(this.getYRot());
                this.setYHeadRot(this.getYRot());
            }
        }

        // 巡航深度：自身所在列海床之上 0.6 格，且不高于海面下 36 格（浅海以海床为准）
        double depth = Math.max(this.seaFloorY(px, pz) + 0.6D, this.level().getSeaLevel() - CRUISE_DROP);
        // 前瞻前方 10 / 22 格海床，遇浅滩提前上浮越障，而不是顶在原地蹭
        Vec3 fwd = this.forward();
        if (target != null && hd > 2.0D) {
            double ahead = Math.max(
                this.seaFloorY(px + fwd.x * 10.0D, pz + fwd.z * 10.0D),
                this.seaFloorY(px + fwd.x * 22.0D, pz + fwd.z * 22.0D));
            depth = Math.max(depth, Math.min(ahead + 2.0D, this.level().getSeaLevel() + 4.0D));
        }
        // 撞上海床 / 浅滩时临时上浮越障：模型高 43 格，需足够抬升量才能贴岸够到岸上猎物
        if (this.horizontalCollision && hd > 2.0D) {
            this.lift = Math.min(this.lift + 0.65D, 56.0D);
        } else if (this.lift > 0.0D) {
            this.lift = Math.max(0.0D, this.lift - 0.15D);
        }
        double vy = Mth.clamp((depth + this.lift - py) * 0.16D, -0.35D, 0.60D);
        this.setDeltaMovement(vx, vy, vz);

        if (target != null && this.tickCount % 40 == 0) {
            float wantYaw = (float) (Mth.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
            EndReverie.logInfo(String.format(
                "[Ogna] move yaw=%.1f want=%.1f mouthDist=%.1f bodyDist=%.1f horiz=%.1f v=(%.2f,%.2f,%.2f) depth=%.1f lift=%.1f y=%.1f coll=%b ground=%b inRange=%b",
                this.getYRot(), wantYaw, this.mouthPos().distanceTo(centerOf(target)),
                this.distanceToBody(target), hd, vx, vy, vz, depth + this.lift, this.lift,
                py, this.horizontalCollision, this.onGround(), inRange));
        }
    }

    private static int getDuration(int state) {
        return switch (state) {
            case 1 -> BITE_DURATION;
            case 2 -> TAIL_DURATION;
            case 3 -> CANNON_DURATION;
            case 4 -> WAVE_DURATION;
            default -> 0;
        };
    }

    private void startAttack(int state) {
        this.entityData.set(DATA_ATTACK_STATE, state);
        this.stateTicks = 0;
        this.entityData.set(DATA_STATE_TICKS, getDuration(state));
        this.attackHitDone = false;
        this.cannonFired = 0;
        this.waveStarted = 0;
        this.lastAttack = state;
    }

    private void finishAttack(int state) {
        if (state == 4) {
            clearWave();
        }
        this.entityData.set(DATA_ATTACK_STATE, 0);
        this.entityData.set(DATA_STATE_TICKS, 0);
        this.stateTicks = 0;
        this.attackCooldown = ATTACK_INTERVAL;
    }

    /** 目标丢失时中止当前攻击：不造成后续伤害/不发射水炮/立即清除已掀起的巨浪 */
    private void abortAttack(int state) {
        if (state == 4) {
            clearWave();
        }
        this.entityData.set(DATA_ATTACK_STATE, 0);
        this.entityData.set(DATA_STATE_TICKS, 0);
        this.stateTicks = 0;
        this.attackCooldown = 15;
    }

    private void tickAttack(int state, LivingEntity target) {
        if (target == null) return;
        ServerLevel serverLevel = (ServerLevel) this.level();
        switch (state) {
            case 1 -> { // 俯首张嘴撕咬：以真实嘴部为伤害与破块中心
                if (!this.attackHitDone && this.stateTicks == 15 && this.isValidAttackTarget(target)) {
                    this.attackHitDone = true;
                    Vec3 mouth = mouthPos();
                    AoEDamage(serverLevel, mouth, 16.0D, 32.0D, 0.7D);
                    breakBlocksAround(serverLevel, mouth, 5.0D, 10);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 32,
                        3.0D, 2.0D, 3.0D, 0.15D);
                }
            }
            case 2 -> { // 转身抬尾拍下：以真实尾部为伤害与破块中心
                if (!this.attackHitDone && this.stateTicks == 23 && this.isValidAttackTarget(target)) {
                    this.attackHitDone = true;
                    Vec3 tail = this.tailPos();
                    AoEDamage(serverLevel, tail, 16.0D, 32.0D, 1.5D);
                    breakBlocksAround(serverLevel, tail, 5.0D, 12);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, tail.x, tail.y, tail.z, 40,
                        4.0D, 2.5D, 4.0D, 0.20D);
                }
            }
            case 3 -> { // 蓄力凝聚 + 从口中发射有毒水炮
                Vec3 mouth = mouthPos();
                if (this.stateTicks < 24) {
                    // 蓄力动画：水珠向同步后的口部汇聚
                    serverLevel.sendParticles(ParticleTypes.BUBBLE, mouth.x, mouth.y, mouth.z, 4,
                        2.5D, 2.5D, 2.5D, -0.08D);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 2,
                        1.5D, 1.5D, 1.5D, 0.02D);
                } else if (this.cannonFired == 0 && this.isValidAttackTarget(target)) {
                    this.cannonFired = 1;
                    Vec3 aim = centerOf(target);
                    Vec3 tv = target.getDeltaMovement();
                    // 抛射物重力 0.03/tick²、初速 1.35：按飞行时间补偿下坠并预测目标位移
                    double flight = mouth.distanceTo(aim) / 1.35D;
                    for (int i = 0; i < 2; i++) {
                        Vec3 predicted = aim.add(tv.x * flight, tv.y * flight, tv.z * flight);
                        flight = mouth.distanceTo(predicted) / 1.35D;
                    }
                    Vec3 aimPoint = aim.add(tv.x * flight, tv.y * flight, tv.z * flight);
                    Vec3 dir = aimPoint.add(0.0D, 0.5D * 0.03D * flight * flight, 0.0D).subtract(mouth);
                    if (dir.lengthSqr() < 1.0E-4D) dir = this.forward();
                    dir = dir.normalize();
                    OgnaWaterCannon cannon = new OgnaWaterCannon(serverLevel, this, dir);
                    cannon.setPos(mouth);
                    serverLevel.addFreshEntity(cannon);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 30,
                        dir.x * 3.0D, dir.y * 3.0D, dir.z * 3.0D, 0.3D);
                }
            }
            case 4 -> { // 昂首长嚎 → 在身前掀起巨浪
                if (this.waveStarted == 0 && this.stateTicks == 24) {
                    this.waveStarted = 1;
                    Vec3 dir = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
                    if (dir.lengthSqr() < 0.01D) dir = this.forward();
                    if (dir.lengthSqr() < 0.01D) dir = new Vec3(1.0D, 0.0D, 0.0D);
                    this.waveDirection = dir.normalize();
                    this.waveLength = 30 + this.random.nextInt(11); // 30~40 格
                    this.waveTraveled = 0;
                    this.waveX = this.getX() + this.waveDirection.x * 10.0D;
                    this.waveZ = this.getZ() + this.waveDirection.z * 10.0D;
                    this.waveY = serverLevel.getSeaLevel();
                }
                if (this.waveStarted == 1) {
                    advanceWave(serverLevel);
                }
            }
            default -> {}
        }
    }

    /** 推进巨浪：每 tick 前进 3 格，铺设 7 格宽水带、破坏方块并伤害碰到的非海洋生物 */
    private void advanceWave(ServerLevel level) {
        int sea = level.getSeaLevel();
        Vec3 right = new Vec3(-this.waveDirection.z, 0.0D, this.waveDirection.x);
        for (int step = 0; step < 3 && this.waveTraveled < this.waveLength; step++) {
            this.waveTraveled += 1;
            this.waveX += this.waveDirection.x;
            this.waveZ += this.waveDirection.z;
            for (int w = -3; w <= 3; w++) {
                int bx = Mth.floor(this.waveX + right.x * w);
                int bz = Mth.floor(this.waveZ + right.z * w);
                // 只处理已加载区块，避免主线程同步加载远处区块
                if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
                for (int by = sea; by <= sea + 1; by++) {
                    BlockPos p = new BlockPos(bx, by, bz);
                    BlockState original = level.getBlockState(p);
                    if (isIndestructible(level, p)) continue;
                    this.wavePlaced.putIfAbsent(p, original);
                    if (original.isAir() || original.is(Blocks.WATER)) {
                        level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
                    } else {
                        level.destroyBlock(p, false);
                        level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
                    }
                }
            }
            Vec3 crest = new Vec3(this.waveX, sea + 1.0D, this.waveZ);
            AoEDamage(level, crest, 6.5D, 32.0D, 1.2D);
            level.sendParticles(ParticleTypes.SPLASH, crest.x, crest.y, crest.z, 18,
                4.0D, 2.5D, 4.0D, 0.25D);
        }
    }

    /** 攻击结束清除巨浪：原本是空气或海水的格子按原状恢复，被冲毁的实体方块保持破坏效果 */
    private void clearWave() {
        if (this.level() instanceof ServerLevel level && !this.wavePlaced.isEmpty()) {
            for (Map.Entry<BlockPos, BlockState> entry : this.wavePlaced.entrySet()) {
                BlockState original = entry.getValue();
                if (!original.isAir() && !original.is(Blocks.WATER)) continue;
                BlockPos p = entry.getKey();
                if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
                BlockState current = level.getBlockState(p);
                if (current.is(Blocks.WATER) || current.isAir()) {
                    level.setBlock(p, original, 3);
                }
            }
        }
        this.wavePlaced.clear();
    }

    // ==================== 生命周期兜底：死亡 / 移除 / 存读档都清掉巨浪残留水 ====================

    @Override
    public void die(DamageSource damageSource) {
        if (!this.level().isClientSide()) {
            this.clearWave();
            this.entityData.set(DATA_ATTACK_STATE, 0);
            this.entityData.set(DATA_STATE_TICKS, 0);
        }
        super.die(damageSource);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide()) {
            this.clearWave();
        }
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (!this.wavePlaced.isEmpty()) {
            ValueOutput.TypedOutputList<Long> pos = output.list("OgnaWavePos", Codec.LONG);
            for (BlockPos p : this.wavePlaced.keySet()) {
                pos.add(p.asLong());
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        // 读档 / 区块重载时攻击状态不会保留，若存档里还残留巨浪水方块立即填回空气
        List<Long> pos = new ArrayList<>();
        input.listOrEmpty("OgnaWavePos", Codec.LONG).forEach(pos::add);
        if (!pos.isEmpty() && this.level() instanceof ServerLevel serverLevel) {
            for (Long packed : pos) {
                BlockPos p = BlockPos.of(packed);
                if (!serverLevel.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
                BlockState current = serverLevel.getBlockState(p);
                if (current.is(Blocks.WATER) || current.isAir()) {
                    serverLevel.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    /** 范围伤害：只按猎物类型过滤，命中范围由 AoE 半径决定 */
    private void AoEDamage(ServerLevel level, Vec3 center, double radius,
                           double damage, double knockback) {
        var source = level.damageSources().mobAttack(this);
        AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius,
            center.x + radius, center.y + radius, center.z + radius);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!this.isPreyType(living)) continue;
            // 巨型目标按碰撞箱边缘判定命中，避免中心点过远导致打不到
            if (living.getBoundingBox().distanceToSqr(center) > radius * radius + 1.0D) continue;
            living.hurt(source, (float) damage);
            living.knockback(knockback, living.getX() - center.x, living.getZ() - center.z);
        }
    }

    private void breakBlocksAround(ServerLevel level, Vec3 center, double radius, int maxBlocks) {
        BlockPos bp = BlockPos.containing(center);
        int r = Mth.ceil(radius);
        int broken = 0;
        for (int dx = -r; dx <= r && broken < maxBlocks; dx++) {
            for (int dy = -r; dy <= r && broken < maxBlocks; dy++) {
                for (int dz = -r; dz <= r && broken < maxBlocks; dz++) {
                    if (dx * dx + dy * dy + dz * dz > radius * radius) continue;
                    BlockPos p = bp.offset(dx, dy, dz);
                    if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
                    if (isIndestructible(level, p)) continue;
                    if (level.getBlockState(p).isAir() || level.getBlockState(p).is(Blocks.WATER)) continue;
                    level.destroyBlock(p, false);
                    broken++;
                }
            }
        }
    }
}
