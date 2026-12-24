package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 海龙欧格娜·古希法路莎：远海巨兽，4 倍体积模型 {@link OgnaModel}。
 *
 * 数值：500 血 / 32 攻 / 0.6 移速 / 0.3 攻速 / 30 追踪 / 10 护甲 / 1.0 击退抗性。
 * 将所有非海洋生物（不在 {@link EntityTypeTags#AQUATIC} 内）视作敌对目标，同等仇恨就近攻击。
 * 自然生成在远海，任意两只水平间隔不小于 {@link OgnaRegistry#MIN_SPACING} 格。
 *
 * 四种攻击随机释放：
 * 1. 俯首张嘴撕咬（头颈组整体俯首 + 下颚开合，前方范围伤害并击碎方块）；
 * 2. 转身抬尾拍下（腹尾组高举猛拍，后方/周围范围伤害与强击退）；
 * 3. 蓄力吐出有毒水炮（放大版雪球 {@link OgnaWaterCannon}，命中实体或方块爆炸）；
 * 4. 昂首长嚎掀起巨浪（前方生成 30~40 格长的水方块带推进，破坏方块、伤害碰到的生物，攻击结束清除）。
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

    private int attackCooldown = 60;
    private int stateTicks = 0;
    private int lastAttack = 0;
    private boolean attackHitDone = false;
    private int cannonFired = 0;
    private int waveStarted = 0;

    // 巨浪状态（仅服务端）
    private final List<BlockPos> wavePlaced = new ArrayList<>();
    private final Map<BlockPos, BlockState> waveOriginal = new HashMap<>();
    private int waveTraveled = 0;
    private int waveLength = 36;
    private Vec3 waveDirection = Vec3.ZERO;
    private double waveX = 0.0D, waveY = 0.0D, waveZ = 0.0D;

    public OgnaEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.moveControl = new OgnaMoveControl(this);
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

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new OgnaAttackGoal());
        this.goalSelector.addGoal(1, new OgnaSwimGoal());
        this.targetSelector.addGoal(0, new OgnaTargetGoal());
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
        int ticks = this.entityData.get(DATA_STATE_TICKS);
        int duration = switch (getAttackState()) {
            case 1 -> BITE_DURATION;
            case 2 -> TAIL_DURATION;
            case 3 -> CANNON_DURATION;
            case 4 -> WAVE_DURATION;
            default -> 1;
        };
        return Mth.clamp(duration - ticks + partialTick, 0.0F, duration);
    }

    /** 与海怪图洛美罗互为敌对的追踪距离（与图洛美罗的 94 格对等） */
    private static final double TULOMERO_RANGE = 94.0D;
    /** 4 倍模型头部中心距实体原点约 35 格；检索/攻击统一以龙身为起点，而非脚底原点 */
    private static final double BODY_REACH = 34.0D;

    /** 目标到龙身（而非脚底实体原点）的近似距离，消除巨型模型导致的贴身超距 */
    private double distanceToBody(LivingEntity living) {
        return Math.max(0.0D, living.distanceTo(this) - BODY_REACH);
    }

    /** 实际头部/口部位置：模型头部在原点上方 33 格、朝向前方 10 格 */
    private Vec3 headPos() {
        Vec3 look = this.getLookAngle();
        double len = Math.sqrt(look.x * look.x + look.z * look.z);
        double fx = len > 1.0E-4D ? look.x / len : 1.0D;
        double fz = len > 1.0E-4D ? look.z / len : 0.0D;
        return this.position().add(fx * 10.0D, 33.0D, fz * 10.0D);
    }

    /** 目标碰撞箱中心，用于俯首撕咬/尾拍的命中判定（避免判定点停在 33 格高的原点上方） */
    private static Vec3 centerOf(LivingEntity living) {
        return new Vec3(living.getX(), living.getY() + living.getBbHeight() * 0.5D, living.getZ());
    }

    /** 所有非海洋生物均为敌对，另与海怪图洛美罗互为敌对；同等仇恨，按距离就近选择 */
    public boolean canPreyOn(LivingEntity living) {
        if (living == null || living == this || !living.isAlive()) return false;
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        if (living.getType() == EndReverie.OGNA.get()) return false;
        // 海怪图洛美罗虽为海洋生物，仍与海龙互为敌对；对等使用 94 格追踪范围
        if (living.getType() == EndReverie.TULOMERO.get()) {
            return distanceToBody(living) <= TULOMERO_RANGE;
        }
        if (living.getType().is(EntityTypeTags.AQUATIC)) return false;
        return distanceToBody(living) <= 30.0D;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;

        int state = getAttackState();
        if (state != 0) {
            this.stateTicks++;
            this.entityData.set(DATA_STATE_TICKS, Math.max(0, getDuration(state) - this.stateTicks));
            tickAttack(state);
            if (this.stateTicks >= getDuration(state)) {
                finishAttack(state);
            }
        } else if (--this.attackCooldown <= 0) {
            this.attackCooldown = ATTACK_INTERVAL;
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

    private void tickAttack(int state) {
        ServerLevel serverLevel = (ServerLevel) this.level();
        LivingEntity target = getTarget();
        switch (state) {
            case 1 -> { // 俯首张嘴撕咬
                if (!this.attackHitDone && this.stateTicks == 15) {
                    this.attackHitDone = true;
                    Vec3 mouth = headPos();
                    Vec3 hit = target != null ? centerOf(target) : mouth;
                    AoEDamage(serverLevel, hit, 12.0D, 32.0D, 0.7D);
                    breakBlocksAround(serverLevel, hit, 4.0D, 10);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 32,
                        3.0D, 2.0D, 3.0D, 0.15D);
                }
            }
            case 2 -> { // 转身抬尾拍下
                if (!this.attackHitDone && this.stateTicks == 23) {
                    this.attackHitDone = true;
                    Vec3 look = this.getLookAngle();
                    double len = Math.sqrt(look.x * look.x + look.z * look.z);
                    double fx = len > 1.0E-4D ? look.x / len : 1.0D;
                    double fz = len > 1.0E-4D ? look.z / len : 0.0D;
                    Vec3 tail = this.position().add(-fx * 30.0D, 10.0D, -fz * 30.0D);
                    Vec3 hit = target != null ? centerOf(target) : tail;
                    AoEDamage(serverLevel, hit, 15.0D, 32.0D, 1.5D);
                    breakBlocksAround(serverLevel, hit, 5.0D, 12);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, tail.x, tail.y, tail.z, 40,
                        4.0D, 2.5D, 4.0D, 0.20D);
                }
            }
            case 3 -> { // 蓄力凝聚 + 发射有毒水炮
                Vec3 mouth = headPos();
                if (this.stateTicks < 24) {
                    // 蓄力动画：水珠向口部汇聚
                    serverLevel.sendParticles(ParticleTypes.BUBBLE, mouth.x, mouth.y, mouth.z, 4,
                        2.5D, 2.5D, 2.5D, -0.08D);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 2,
                        1.5D, 1.5D, 1.5D, 0.02D);
                } else if (this.cannonFired == 0) {
                    this.cannonFired = 1;
                    Vec3 dir = target != null
                        ? new Vec3(target.getX() - mouth.x, (target.getY() + 1.0D) - mouth.y,
                            target.getZ() - mouth.z).normalize()
                        : this.getLookAngle().normalize();
                    OgnaWaterCannon cannon = new OgnaWaterCannon(serverLevel, this, dir);
                    cannon.setPos(mouth);
                    serverLevel.addFreshEntity(cannon);
                    serverLevel.sendParticles(ParticleTypes.SPLASH, mouth.x, mouth.y, mouth.z, 30,
                        3.0D, 3.0D, 3.0D, 0.3D);
                }
            }
            case 4 -> { // 昂首长嚎 → 在身前掀起巨浪
                if (this.waveStarted == 0 && this.stateTicks == 24) {
                    this.waveStarted = 1;
                    Vec3 dir = target != null
                        ? new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ())
                        : this.getLookAngle().multiply(1.0D, 0.0D, 1.0D);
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
                            this.waveOriginal.put(p, original);
                        }
                    } else {
                        level.destroyBlock(p, false);
                        level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
                        this.wavePlaced.add(p);
                        this.waveOriginal.put(p, Blocks.AIR.defaultBlockState());
                    }
                }
            }
            Vec3 crest = new Vec3(this.waveX, sea + 1.0D, this.waveZ);
            AoEDamage(level, crest, 6.5D, 32.0D, 1.2D);
            level.sendParticles(ParticleTypes.SPLASH, crest.x, crest.y, crest.z, 18,
                4.0D, 2.5D, 4.0D, 0.25D);
        }
    }

    /** 攻击结束清除巨浪水方块：原本是水则恢复水，其余清空 */
    private void clearWave() {
        if (this.level().isClientSide()) return;
        ServerLevel level = (ServerLevel) this.level();
        for (BlockPos p : this.wavePlaced) {
            BlockState original = this.waveOriginal.getOrDefault(p, Blocks.AIR.defaultBlockState());
            BlockState current = level.getBlockState(p);
            if (current.is(Blocks.WATER) || current.is(Blocks.AIR)) {
                level.setBlock(p, original.is(Blocks.WATER) ? Blocks.WATER.defaultBlockState()
                    : Blocks.AIR.defaultBlockState(), 3);
            }
        }
        this.wavePlaced.clear();
        this.waveOriginal.clear();
    }

    private void AoEDamage(ServerLevel level, Vec3 center, double radius,
                           double damage, double knockback) {
        var source = level.damageSources().mobAttack(this);
        AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius,
            center.x + radius, center.y + radius, center.z + radius);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!canPreyOn(living)) continue;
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

    // ==================== AI ====================

    private class OgnaAttackGoal extends Goal {
        OgnaAttackGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return getTarget() != null && getTarget().isAlive()
                && getAttackState() == 0 && attackCooldown <= 0;
        }

        @Override
        public boolean canContinueToUse() {
            return getAttackState() != 0;
        }

        @Override
        public void start() {
            LivingEntity target = getTarget();
            double dist = distanceToBody(target);
            int[] pool = dist < 16.0D ? new int[]{1, 2, 3, 4} : new int[]{3, 4, 1, 2};
            int choice = pool[random.nextInt(pool.length)];
            if (choice == lastAttack && random.nextInt(3) == 0) {
                choice = pool[random.nextInt(pool.length)];
            }
            startAttack(choice);
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null && target.isAlive()) {
                getLookControl().setLookAt(target, 10.0F, 10.0F);
            }
        }
    }

    /** 追击猎物或远海巡游 */
    private class OgnaSwimGoal extends Goal {
        private int wanderTicks = 0;
        private double wanderX, wanderY, wanderZ;

        OgnaSwimGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getAttackState() == 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null && target.isAlive()) {
                // 4 倍模型脚底原点在水下 12 格时龙身才入水（模型整体在原点上方 4~40 格），
                // 目标在水下时不高于目标且不穿海底
                double desiredY = target.getY() > level().getSeaLevel() - 2.0D
                    ? swimDepth(target.getX(), target.getZ())
                    : Math.max(target.getY(), swimDepth(target.getX(), target.getZ()));
                moveControl.setWantedPosition(target.getX(), desiredY, target.getZ(), 1.0D);
                return;
            }
            if (wanderTicks-- <= 0) {
                wanderTicks = 120 + random.nextInt(140);
                wanderX = getX() + (random.nextDouble() - 0.5D) * 64.0D;
                wanderZ = getZ() + (random.nextDouble() - 0.5D) * 64.0D;
                wanderY = swimDepth(wanderX, wanderZ) + (random.nextDouble() - 0.5D) * 4.0D;
            }
            moveControl.setWantedPosition(wanderX, wanderY, wanderZ, 0.7D);
        }
    }

    /** 潜游深度：脚底压到水下 12 格让 4 倍龙身入水，浅海则以海底上方 2 格为底，避免穿地或漂浮水面 */
    private double swimDepth(double x, double z) {
        int sea = this.level().getSeaLevel();
        int floor = this.level().getHeight(Heightmap.Types.OCEAN_FLOOR,
            Mth.floor(x), Mth.floor(z));
        return Math.max(floor + 2.0D, sea - 12.0D);
    }

    /** 所有非海洋生物与海怪图洛美罗同等仇恨，就近选择；普通目标 30 格、图洛美罗 94 格 */
    private class OgnaTargetGoal extends TargetGoal {
        private LivingEntity found;
        private int retargetTicks = 0;

        OgnaTargetGoal() {
            super(OgnaEntity.this, false, true);
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (getTarget() != null && getTarget().isAlive()) return false;
            if (level().getDifficulty() == Difficulty.PEACEFUL) return false;
            this.found = findNearest(null);
            return this.found != null;
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = getTarget();
            if (target == null || !target.isAlive()) return false;
            // 父类默认按 FOLLOW_RANGE(30) 从脚底原点清目标，巨型模型会一锁定就被清掉
            if (!canPreyOn(target)) return false;
            // 就近原则：锁定后每 20 tick 重评估一次，明显更近（近 4 格以上）就切换目标
            if (++this.retargetTicks >= 20) {
                this.retargetTicks = 0;
                LivingEntity nearer = findNearest(target);
                if (nearer != null) {
                    setTarget(nearer);
                }
            }
            return true;
        }

        @Override
        public void start() {
            this.retargetTicks = 0;
            setTarget(this.found);
        }

        /** 扫描 128 格内可猎物，返回比 current 明显更近（至少近 4 格）的最近者；current 为 null 时找最近 */
        private LivingEntity findNearest(LivingEntity current) {
            int scan = (int) (TULOMERO_RANGE + BODY_REACH);
            AABB box = new AABB(getX(), getY(), getZ(), getX(), getY(), getZ()).inflate(scan);
            LivingEntity best = null;
            double bestDist = current == null ? Double.MAX_VALUE : distanceToBody(current) - 4.0D;
            for (LivingEntity living : level().getEntitiesOfClass(LivingEntity.class, box)) {
                if (living == current || !canPreyOn(living)) continue;
                double d = distanceToBody(living);
                if (d >= bestDist) continue;
                best = living;
                bestDist = d;
            }
            return best;
        }
    }

    /** 不依赖地面可走判定的水中移动控制 */
    private static class OgnaMoveControl extends MoveControl {
        OgnaMoveControl(PathfinderMob mob) {
            super(mob);
        }

        @Override
        public void tick() {
            if (this.operation != Operation.MOVE_TO) return;
            double dx = this.wantedX - this.mob.getX();
            double dy = this.wantedY - this.mob.getY();
            double dz = this.wantedZ - this.mob.getZ();
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 0.5D) {
                this.operation = Operation.WAIT;
                return;
            }
            float speed = (float) (this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED) * this.speedModifier);
            double accel = speed * 0.25D;
            this.mob.setDeltaMovement(this.mob.getDeltaMovement().add(
                dx / dist * accel, dy / dist * accel, dz / dist * accel));
            this.mob.setYRot(Mth.lerp(0.06F, this.mob.getYRot(),
                (float) (Mth.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F));
        }
    }
}
