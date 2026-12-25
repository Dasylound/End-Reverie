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
import java.util.List;

/**
 * 海龙欧格娜·古希法路莎：远海巨兽，4 倍体积模型 {@link OgnaModel}（约 55 格长、40 格高、原点在头颈下方附近）。
 *
 * 数值：500 血 / 32 攻 / 0.6 移速 / 0.3 攻速 / 30 追踪 / 10 护甲 / 1.0 击退抗性。
 * 将所有非海洋生物（不在 {@link EntityTypeTags#AQUATIC} 内，另与图洛美罗互为敌对）视作敌对目标，
 * 同等仇恨就近攻击；仇恨距离以龙身包围盒为基准（模型极大，用脚底原点会漏掉贴身猎物）。
 * 自然生成在远海，任意两只水平间隔不小于 {@link OgnaRegistry#MIN_SPACING} 格。
 *
 * 移动、索敌、攻击全部在本类 tick 内直接驱动（不走 GoalSelector / MoveControl），
 * 每次 tick 直接写入速度矢量：巡航深度取「自身所在列海床之上 0.6 格」与「海面下 20 格」的较高者，
 * 龙身下段真正沉入水中而不是浮在水面上；撞击海床时自动上浮越障。
 *
 * 四种攻击随机释放：
 * 1. 俯首张嘴撕咬（头颈组整体俯首 + 下颚开合，前方范围伤害并击碎方块）；
 * 2. 转身抬尾拍下（腹尾组高举猛拍，后方/周围范围伤害与强击退）；
 * 3. 蓄力吐出有毒水炮（12 倍雪球 {@link OgnaWaterCannon}，命中实体或方块爆炸）；
 * 4. 昂首长嚎掀起巨浪（前方生成 30~40 格长的水方块带推进，破坏方块、伤害碰到的生物，攻击结束/中止/死亡/读档均清除）。
 *
 * 攻击只在存在存活且在范围内的目标时起手；攻击过程中目标死亡、逃出范围或消失会立即中止（不空放、不留水）。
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

    /** 普通猎物由龙身向外 30 格内锁定；海怪图洛美罗对等 94 格 */
    private static final double PREY_RANGE = 30.0D;
    private static final double TULOMERO_RANGE = 94.0D;
    /**
     * 龙身实际模型包围盒（4 倍模型逐 cube 实测，相对实体原点、以龙自身朝向为基准）：
     * 前向 -44.4（尾尖）~ +15.6（吻端）、侧向 -0.5 ~ +2.5、高度 +4.1 ~ +43.0。
     */
    private static final double BODY_MIN_FORWARD = -44.5D;
    private static final double BODY_MAX_FORWARD = 15.6D;
    private static final double BODY_MIN_LATERAL = -0.5D;
    private static final double BODY_MAX_LATERAL = 2.5D;
    private static final double BODY_MIN_UP = 4.1D;
    private static final double BODY_MAX_UP = 43.0D;
    /** 头颈枢轴与嘴部锚点（bb_main 局部模型单位）：锚点取上下颚咬合中心，随头颈俯仰绕枢轴转动 */
    private static final double PIVOT_X = -45.0D, PIVOT_Y = -25.0D, PIVOT_Z = 3.0D;
    private static final double MOUTH_REL_X = 95.5156D, MOUTH_REL_Y = -102.2531D, MOUTH_REL_Z = -0.0156D;
    /** bb_main：T(-27.9375,-22.1875,2.0625) * Ry(+90°) * S(4.0)，即模型 4 倍放大并让头部朝实体正前方 */
    private static final double BB_OFFSET_X = -27.9375D, BB_OFFSET_Y = -22.1875D, BB_OFFSET_Z = 2.0625D;
    private static final double BB_SCALE = 4.0D;
    /** 巡航时原点压到海面下方 20 格（受海床限制），让龙身下段真正入水 */
    private static final double CRUISE_DROP = 20.0D;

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

    // 巨浪状态（仅服务端）：记录本次巨浪铺设过的水方块位置，攻击结束一律填回空气
    private final List<BlockPos> wavePlaced = new ArrayList<>();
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
            .add(Attributes.FOLLOW_RANGE, 30.0D)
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

    /** 判断是否为远海：水深至少 minDepth 格，且周围 32 格内没有干燥陆地列 */
    public static boolean isOpenDeepSea(net.minecraft.world.level.ServerLevelAccessor level,
                                        BlockPos pos, int minDepth) {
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

    private static boolean isDryLandColumn(net.minecraft.world.level.ServerLevelAccessor level,
                                           int x, int z, int seaLevel) {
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

    /** 猎物类型规则：非海洋生物全部敌对，另与图洛美罗互为敌对；创造/旁观玩家不敌对 */
    public boolean isPreyType(LivingEntity living) {
        if (living == null || living == this || !living.isAlive()) return false;
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        if (living instanceof net.minecraft.world.entity.decoration.ArmorStand) return false;
        if (living.getType() == EndReverie.OGNA.get()) return false;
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

    /** 当前攻击姿态下头颈组的俯仰角（与 {@link OgnaModel#setupAnim} 同一套公式，服务端用于算嘴部位置） */
    private float currentHeadRot() {
        int state = this.getAttackState();
        if (state == 0) return 0.0F;
        float phase = Mth.clamp((float) (getDuration(state) - this.stateTicks), 0.0F, (float) getDuration(state));
        return switch (state) {
            case 1 -> {
                float t = phase / 34.0F;
                float bite = t < 0.42F ? Mth.sin(t / 0.42F * ((float) Math.PI * 0.5F))
                    : Math.max(0.0F, 1.0F - (t - 0.42F) / 0.58F);
                yield -bite * 0.42F;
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
        double c = Math.cos(this.currentHeadRot()), s = Math.sin(this.currentHeadRot());
        double rx = MOUTH_REL_X * c - MOUTH_REL_Y * s;
        double ry = MOUTH_REL_X * s + MOUTH_REL_Y * c;
        double qx = PIVOT_X + rx;
        double qy = PIVOT_Y + ry;
        double qz = PIVOT_Z + MOUTH_REL_Z;
        double wx = BB_OFFSET_X + BB_SCALE * qz;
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

        // 1) 目标校验（带 6 格回滞）+ 每 10 tick 就近重选
        LivingEntity target = this.getTarget();
        if (target != null && (!this.isPreyType(target)
            || this.distanceToBody(target) > this.rangeOf(target) + 6.0D)) {
            this.setTarget(null);
            target = null;
        }
        if (target == null || this.tickCount % 10 == 0) {
            LivingEntity nearer = this.findNearestPrey(target);
            if (nearer != null) {
                this.setTarget(nearer);
                target = nearer;
            }
        }

        // 2) 推进当前攻击；目标死亡 / 逃出范围 / 消失 / 自身濒死时立即中止，绝不对空放招
        int state = this.getAttackState();
        if (state != 0) {
            if (target == null || this.isDeadOrDying()) {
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

        // 3) 兜底：不在巨浪攻击中却残留水方块（中止 / 死亡 / 卸载 / 读档 / 状态异常）一律清除
        if ((state != 4 || this.isDeadOrDying()) && !this.wavePlaced.isEmpty()) {
            this.clearWave();
        }

        // 4) 起手：必须存在真实存活且在仇恨范围内的目标，没有敌人就不释放任何攻击
        if (state == 0 && target != null && this.attackCooldown <= 0
            && !this.isDeadOrDying() && this.canPreyOn(target)) {
            double d = this.distanceToBody(target);
            int[] pool = d <= 15.0D ? new int[]{1, 2, 3, 4} : new int[]{3, 4};
            int choice = pool[this.random.nextInt(pool.length)];
            if (choice == this.lastAttack && this.random.nextInt(3) == 0) {
                choice = pool[this.random.nextInt(pool.length)];
            }
            this.startAttack(choice);
            state = choice;
        }

        this.steerAndSwim(target, state);
    }

    /** 转向 + 游动：直接写入速度矢量（追击 / 攻击时缓速贴近 / 无目标时远海巡游） */
    private void steerAndSwim(LivingEntity target, int state) {
        double px = this.getX(), py = this.getY(), pz = this.getZ();
        double wantX, wantZ, speed;
        if (target != null) {
            wantX = target.getX();
            wantZ = target.getZ();
            speed = state == 0 ? 0.34D : 0.10D;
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
                this.setYRot(turnTowards(this.getYRot(), wantYaw, 7.0F));
                this.setYBodyRot(this.getYRot());
                this.setYHeadRot(this.getYRot());
            }
        }

        // 巡航深度：自身所在列海床之上 0.6 格，且不高于海面下 20 格（浅海以海床为准）
        double depth = Math.max(this.seaFloorY(px, pz) + 0.6D, this.level().getSeaLevel() - CRUISE_DROP);
        // 撞上海床 / 浅滩时临时上浮越障
        if (this.horizontalCollision && hd > 4.0D) {
            this.lift = Math.min(this.lift + 0.35D, 16.0D);
        } else if (this.lift > 0.0D) {
            this.lift = Math.max(0.0D, this.lift - 0.15D);
        }
        double vy = Mth.clamp((depth + this.lift - py) * 0.12D, -0.35D, 0.35D);
        this.setDeltaMovement(vx, vy, vz);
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
            case 1 -> { // 俯首张嘴撕咬
                if (!this.attackHitDone && this.stateTicks == 15) {
                    this.attackHitDone = true;
                    Vec3 mouth = mouthPos();
                    Vec3 hit = centerOf(target);
                    AoEDamage(serverLevel, hit, 12.0D, 32.0D, 0.7D);
                    breakBlocksAround(serverLevel, hit, 4.0D, 10);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 32,
                        3.0D, 2.0D, 3.0D, 0.15D);
                }
            }
            case 2 -> { // 转身抬尾拍下
                if (!this.attackHitDone && this.stateTicks == 23) {
                    this.attackHitDone = true;
                    Vec3 fwd = this.forward();
                    Vec3 tail = this.position().add(-fwd.x * 28.0D, 14.0D, -fwd.z * 28.0D);
                    Vec3 hit = centerOf(target);
                    AoEDamage(serverLevel, hit, 15.0D, 32.0D, 1.5D);
                    breakBlocksAround(serverLevel, hit, 5.0D, 12);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, tail.x, tail.y, tail.z, 40,
                        4.0D, 2.5D, 4.0D, 0.20D);
                }
            }
            case 3 -> { // 蓄力凝聚 + 发射有毒水炮
                Vec3 mouth = mouthPos();
                if (this.stateTicks < 24) {
                    // 蓄力动画：水珠向口部汇聚
                    serverLevel.sendParticles(ParticleTypes.BUBBLE, mouth.x, mouth.y, mouth.z, 4,
                        2.5D, 2.5D, 2.5D, -0.08D);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 2,
                        1.5D, 1.5D, 1.5D, 0.02D);
                } else if (this.cannonFired == 0) {
                    this.cannonFired = 1;
                    Vec3 aim = centerOf(target);
                    // 抛射物重力 0.03/tick²、初速 1.35：按飞行时间补偿下坠
                    double flight = Math.sqrt(mouth.distanceToSqr(aim)) / 1.35D;
                    Vec3 dir = aim.add(0.0D, 0.5D * 0.03D * flight * flight, 0.0D).subtract(mouth);
                    if (dir.lengthSqr() < 1.0E-4D) dir = this.forward();
                    OgnaWaterCannon cannon = new OgnaWaterCannon(serverLevel, this, dir.normalize());
                    cannon.setPos(mouth);
                    serverLevel.addFreshEntity(cannon);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 30,
                        3.0D, 3.0D, 3.0D, 0.3D);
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
                for (int by = sea; by <= sea + 1; by++) {
                    BlockPos p = new BlockPos(bx, by, bz);
                    BlockState original = level.getBlockState(p);
                    if (isIndestructible(level, p)) continue;
                    if (original.isAir() || original.is(Blocks.WATER)) {
                        level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
                        if (!this.wavePlaced.contains(p)) {
                            this.wavePlaced.add(p);
                        }
                    } else {
                        level.destroyBlock(p, false);
                        level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
                        if (!this.wavePlaced.contains(p)) {
                            this.wavePlaced.add(p);
                        }
                    }
                }
            }
            Vec3 crest = new Vec3(this.waveX, sea + 1.0D, this.waveZ);
            AoEDamage(level, crest, 6.5D, 32.0D, 1.2D);
            level.sendParticles(ParticleTypes.SPLASH, crest.x, crest.y, crest.z, 18,
                4.0D, 2.5D, 4.0D, 0.25D);
        }
    }

    /** 攻击结束清除巨浪：所有被巨浪铺过的水方块直接填回空气（原本是海面水源的格子也清成空气） */
    private void clearWave() {
        if (this.level() instanceof ServerLevel level && !this.wavePlaced.isEmpty()) {
            for (BlockPos p : this.wavePlaced) {
                BlockState current = level.getBlockState(p);
                if (current.is(Blocks.WATER) || current.isAir()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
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
            for (BlockPos p : this.wavePlaced) {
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
                    if (isIndestructible(level, p)) continue;
                    if (level.getBlockState(p).isAir() || level.getBlockState(p).is(Blocks.WATER)) continue;
                    level.destroyBlock(p, false);
                    broken++;
                }
            }
        }
    }
}
