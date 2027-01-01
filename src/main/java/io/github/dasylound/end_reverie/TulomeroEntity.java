package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * 海怪图洛美罗·德拉希·霍路波东：深海巨兽。
 *
 * 数值：200 血 / 18 攻 / 0.4 移速 / 0.3 攻速 / 94 追踪 / 9 护甲。
 * 只在远离陆地的海洋生成（深水 ≥12 格、离岸 ≥24 格），任意两只水平间隔不小于 {@link TulomeroRegistry#MIN_SPACING} 格。
 *
 * 主动袭击：远离陆地的玩家、村民、吸血鬼、狼人（泡在海里或站在海面上的方块/平台/船上都算）；
 * 以及 94 格追踪范围内的石像鬼、铁傀儡、铜傀儡与牛、羊、鸡、猪。所有猎物仇恨值相同，同等条件下优先攻击最近的。
 * 攻击可摧毁方块，三种攻击均为范围伤害且随机释放：
 * 1. 挥起 1~5 根触手砸击，对周围 13 格内所有猎物造成 18 点伤害并砸碎附近方块；
 * 2. 移动到目标下方，张开口器（露出红色口部贴图）贴近生物持续咀嚼并咬碎方块；
 * 3. 口部蓄力后喷射有毒墨汁（墨鱼墨汁粒子放大版，参考龙息），在海上堆积墨汁云遮蔽玩家视线。
 */
public class TulomeroEntity extends PathfinderMob {

    private static final EntityDataAccessor<Integer> DATA_STRIKE_TICKS =
        SynchedEntityData.defineId(TulomeroEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STRIKE_MASK =
        SynchedEntityData.defineId(TulomeroEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CHEW_TICKS =
        SynchedEntityData.defineId(TulomeroEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SPRAY_TICKS =
        SynchedEntityData.defineId(TulomeroEntity.class, EntityDataSerializers.INT);

    private static final int STRIKE_DURATION = 34;
    private static final int CHEW_DURATION = 52;
    private static final int SPRAY_DURATION = 78;   // 16 tick 蓄力 + 62 tick 连射
    private static final int ATTACK_INTERVAL = 66;  // 攻速 0.3 ≈ 3.3 秒一次

    /** 10 倍模型下口器（约 y=15.1）距实体脚底的高度，咀嚼定位与喷墨起点都用它 */
    public static final double MOUTH_HEIGHT = 15.1D;
    /** 咀嚼伤害/击退范围半径（随体型放大） */
    private static final double CHEW_RADIUS = 12.0D;
    /** 触手砸击伤害/击退范围半径（随体型放大） */
    private static final double STRIKE_RADIUS = 26.0D;

    private int attackCooldown = 40;
    private int attackState = 0;  // 0 待机, 1 触手挥击, 2 口器咀嚼, 3 喷射墨汁
    private int stateTicks = 0;
    private int strikeHitDone = 0;
    private int chewHitCounter = 0;
    private int sprayFireCounter = 0;
    private LivingEntity chewTarget;

    public TulomeroEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.moveControl = new TulomeroMoveControl(this);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 200.0D)
            .add(Attributes.ATTACK_DAMAGE, 18.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.4D)
            .add(Attributes.ATTACK_SPEED, 0.3D)
            .add(Attributes.FOLLOW_RANGE, 94.0D)
            .add(Attributes.ARMOR, 9.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STRIKE_TICKS, 0);
        builder.define(DATA_STRIKE_MASK, 0);
        builder.define(DATA_CHEW_TICKS, 0);
        builder.define(DATA_SPRAY_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new TulomeroAttackGoal());
        this.goalSelector.addGoal(1, new TulomeroSwimGoal());
        this.targetSelector.addGoal(0, new TulomeroTargetGoal());  // 所有猎物同等仇恨，就近选择
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false; // 700 格间隔的深海巨兽常驻，不因玩家远离而消失
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 1;
    }

    /** 自然生成要求的最小水深（格） */
    public static final int MIN_SPAWN_DEPTH = 12;

    /**
     * 水中自然生成条件：位于海洋群系、水深至少 12 格、贴海床、
     * 远离陆地（半径 24 格内无自然陆地列），且距任意同类 ≥ 700 格。
     */
    public static boolean checkTulomeroSpawnRules(EntityType<TulomeroEntity> type,
                                                  net.minecraft.world.level.ServerLevelAccessor level,
                                                  EntitySpawnReason reason, BlockPos pos,
                                                  RandomSource random) {
        if (reason != EntitySpawnReason.NATURAL) return true;
        // 主线程只检查已加载区块：采样邻域（5×5 区块）未全部加载时直接放弃，避免同步加载卡顿
        if (level instanceof ServerLevel serverLevel) {
            if (!OgnaChunkGuard.areaLoaded(serverLevel, pos)) return false;
            if (!serverLevel.getBiome(pos).is(BiomeTags.IS_OCEAN)) return false;
        }
        for (int y = pos.getY(); y < pos.getY() + MIN_SPAWN_DEPTH && y < level.getHeight(); y++) {
            if (!level.getFluidState(pos.atY(y)).is(net.minecraft.tags.FluidTags.WATER)) return false;
        }
        BlockState below = level.getBlockState(pos.below());
        if (below.isAir() || !below.getFluidState().isEmpty()) return false;
        if (level instanceof ServerLevel serverLevel) {
            // 700 格内已有同类（登记记录或已加载实体）则不再生成
            if (!TulomeroRegistry.hasSpacing(serverLevel, pos.getX(), pos.getZ())) return false;
            // 只在远离陆地的海洋生成
            return isFarFromLand(serverLevel, pos.getX(), pos.getZ());
        }
        return true;
    }

    // ==================== 客户端动画状态 ====================

    public float getTentacleStrike(float partialTick) {
        int ticks = this.entityData.get(DATA_STRIKE_TICKS);
        if (ticks <= 0) return 0.0F;
        return Mth.clamp(1.0F - (ticks - partialTick) / STRIKE_DURATION, 0.0F, 1.0F);
    }

    public int getStrikeMask() {
        return this.entityData.get(DATA_STRIKE_MASK);
    }

    public float getChewOpen(float partialTick) {
        int ticks = this.entityData.get(DATA_CHEW_TICKS);
        if (ticks <= 0) return 0.0F;
        float t = 1.0F - (ticks - partialTick) / CHEW_DURATION;
        return Mth.clamp((float) Math.sin(t * Math.PI), 0.0F, 1.0F);
    }

    public float getInkSpray(float partialTick) {
        int ticks = this.entityData.get(DATA_SPRAY_TICKS);
        if (ticks <= 0) return 0.0F;
        return Mth.clamp((ticks - partialTick) / SPRAY_DURATION, 0.0F, 1.0F);
    }

    // ==================== 目标筛选 ====================

    /** 远离陆地的玩家、村民、吸血鬼、狼人（泡在海里，或站在海面上的方块/平台/船上） */
    public static boolean isSeaPrey(LivingEntity living) {
        boolean typeOk = (living instanceof Player player && !player.isCreative() && !player.isSpectator())
            || living instanceof Villager
            || living.getType() == EndReverie.LOWER_VAMPIRE.get()
            || living.getType() == EndReverie.ADVANCED_VAMPIRE.get()
            || living.getType() == EndReverie.WEREWOLF.get();
        return typeOk && isFarFromLand(living);
    }

    /** 陆海判定半径：离任何陆地列超过该格数才算“远离陆地” */
    private static final int LAND_SCAN_RADIUS = 24;
    /** 陆海判定采样步长（粗采样，控制开销） */
    private static final int LAND_SCAN_STEP = 6;

    /**
     * 生物是否远离陆地（与是否泡在水里、是否踩着方块无关，只看位置）：
     * 以生物为中心、半径 {@link #LAND_SCAN_RADIUS} 格内粗采样海平面附近的体素列，
     * 只要某一列在海平面上下是干燥的实体地面（陆地/沙滩/礁石），就认为离岸太近；
     * 周围全是海水（哪怕生物正泡在海里、踩着船、木板平台或浮空方块），则算远离陆地的海上。
     */
    public static boolean isFarFromLand(LivingEntity living) {
        if (!(living.level() instanceof ServerLevel level)) return false;
        BlockPos origin = living.blockPosition();
        return isFarFromLand(level, origin.getX(), origin.getZ());
    }

    /** 世界坐标 (x,z) 周围 {@link #LAND_SCAN_RADIUS} 格内是否没有自然陆地列（远离陆地的海洋） */
    public static boolean isFarFromLand(ServerLevel level, int x, int z) {
        int seaLevel = level.getSeaLevel();
        int radiusSq = LAND_SCAN_RADIUS * LAND_SCAN_RADIUS;
        for (int dx = -LAND_SCAN_RADIUS; dx <= LAND_SCAN_RADIUS; dx += LAND_SCAN_STEP) {
            for (int dz = -LAND_SCAN_RADIUS; dz <= LAND_SCAN_RADIUS; dz += LAND_SCAN_STEP) {
                if (dx * dx + dz * dz > radiusSq) continue;
                if (isLandColumn(level, x + dx, z + dz, seaLevel)) return false;
            }
        }
        return true;
    }

    /**
     * 判定一列是否属于自然陆地：
     * 从海平面上方 2 层向下扫描到海平面下方 1 层——
     * 先碰到水/海冰 → 海域列；
     * 碰到实体方块时，还要求该方块下方一直到海平面下 {@link #LAND_DEPTH} 层都是连续实体地面，
     * 以此排除玩家搭在海面上的木板/泥土薄平台、船只、浮空方块（它们下方是水或空气）。
     */
    private static boolean isLandColumn(ServerLevel level, int x, int z, int seaLevel) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = seaLevel + 2; y >= seaLevel - 1; y--) {
            BlockState state = level.getBlockState(cursor.set(x, y, z));
            if (!state.getFluidState().isEmpty()) return false;  // 有水 → 海域列
            if (state.is(BlockTags.ICE)) return false;           // 海冰/浮冰视作水
            if (state.blocksMotion()) {
                return isDeepNaturalGround(level, x, y - 1, z, seaLevel);
            }
        }
        return false;
    }

    /** 陆地判定深度：实体地面需要连续延伸到海平面以下这么多层，才算自然陆地而非人造薄平台 */
    private static final int LAND_DEPTH = 6;

    private static boolean isDeepNaturalGround(ServerLevel level, int x, int startY, int z, int seaLevel) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int bottom = seaLevel - LAND_DEPTH;
        for (int y = startY; y >= bottom; y--) {
            BlockState state = level.getBlockState(cursor.set(x, y, z));
            if (!state.getFluidState().isEmpty()) return false;
            if (state.is(BlockTags.ICE)) return false;
            if (!state.blocksMotion()) return false;
        }
        return true;
    }

    /** 追踪范围内的石像鬼、铁傀儡、铜傀儡、牛、羊、鸡、猪（海上/岸边/陆地，无需远离陆地） */
    public static boolean isSurfacePrey(LivingEntity living) {
        return living.getType() == EndReverie.GARGOYLE.get()
            || living instanceof IronGolem
            || living instanceof CopperGolem
            || living instanceof Cow
            || living instanceof Sheep
            || living instanceof Chicken
            || living instanceof Pig;
    }

    public boolean canPreyOn(LivingEntity living) {
        // 与海龙欧格娜·古希法路莎互为敌对，不受远离陆地条件限制
        if (living instanceof net.minecraft.world.entity.player.Player player
            && OceanPactEvents.isProtected(player, TulomeroEntity.this)) return false;
        return living != this && living.isAlive()
            && (living.getType() == EndReverie.OGNA.get() || isSeaPrey(living) || isSurfacePrey(living));
    }

    // ==================== 三种攻击 ====================

    private void startAttack(int state) {
        this.attackState = state;
        this.stateTicks = 0;
        this.strikeHitDone = 0;
        this.chewHitCounter = 0;
        this.sprayFireCounter = 0;
        this.chewTarget = state == 2 ? this.getTarget() : null;
        if (state == 1) {
            // 随机挑 1~5 根触手
            int count = 1 + this.random.nextInt(5);
            int mask = 0;
            for (int i = 0; i < count; i++) {
                int bit;
                int guard = 0;
                do { bit = this.random.nextInt(16); guard++; }
                while ((mask & (1 << bit)) != 0 && guard < 40);
                mask |= (1 << bit);
            }
            this.entityData.set(DATA_STRIKE_MASK, mask);
            this.entityData.set(DATA_STRIKE_TICKS, STRIKE_DURATION);
        } else {
            this.entityData.set(DATA_STRIKE_MASK, 0);
            this.entityData.set(DATA_STRIKE_TICKS, 0);
        }
        this.entityData.set(DATA_CHEW_TICKS, state == 2 ? CHEW_DURATION : 0);
        this.entityData.set(DATA_SPRAY_TICKS, state == 3 ? SPRAY_DURATION : 0);
    }

    private void endAttack() {
        this.attackState = 0;
        this.stateTicks = 0;
        this.chewTarget = null;
        this.entityData.set(DATA_STRIKE_TICKS, 0);
        this.entityData.set(DATA_STRIKE_MASK, 0);
        this.entityData.set(DATA_CHEW_TICKS, 0);
        this.entityData.set(DATA_SPRAY_TICKS, 0);
        this.attackCooldown = ATTACK_INTERVAL;
    }

    /** 第一式：1~5 根触手扬起砸下，命中周围猎物并摧毁方块 */
    private void tickTentacleStrike() {
        this.stateTicks++;
        this.entityData.set(DATA_STRIKE_TICKS, Math.max(0, STRIKE_DURATION - this.stateTicks));
        if (this.stateTicks == 18 && this.strikeHitDone == 0) {
            this.strikeHitDone = 1;
            double damage = this.getAttributeValue(Attributes.ATTACK_DAMAGE);
            AABB box = new AABB(this.getX(), this.getY(), this.getZ(),
                this.getX(), this.getY() + 20.0D, this.getZ()).inflate(STRIKE_RADIUS);
            boolean hitAny = false;
            for (LivingEntity living : this.level().getEntitiesOfClass(LivingEntity.class, box, this::canPreyOn)) {
                if (living.distanceTo(this) <= STRIKE_RADIUS) {
                    living.hurt(this.level().damageSources().mobAttack(this), (float) damage);
                    living.knockback(0.6D, living.getX() - this.getX(), living.getZ() - this.getZ());
                    hitAny = true;
                }
            }
            Vec3 hitPos = this.getTarget() != null
                ? this.getTarget().position().add(0, 1.0, 0)
                : this.position().add(this.getLookAngle().scale(10.0)).add(0, 6.0, 0);
            breakBlocksAround(hitPos.x, hitPos.y, hitPos.z, 8.0D, 20);
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SQUID_INK, hitPos.x, hitPos.y, hitPos.z,
                    16, 3.0D, 2.0D, 3.0D, 0.02D);
            }
        }
        if (this.stateTicks >= STRIKE_DURATION) this.endAttack();
    }

    /** 第二式：移动到猎物下方，张开口器贴住猎物咀嚼 */
    private void tickChew() {
        this.stateTicks++;
        this.entityData.set(DATA_CHEW_TICKS, Math.max(0, CHEW_DURATION - this.stateTicks));
        LivingEntity target = this.chewTarget;
        if (target == null || !target.isAlive() || this.stateTicks >= CHEW_DURATION) {
            this.endAttack();
            return;
        }
        // 模型口器位于实体脚底上方约 MOUTH_HEIGHT 格，故自身移动到目标脚下方 MOUTH_HEIGHT 处
        double desiredX = target.getX();
        double desiredY = target.getY() - MOUTH_HEIGHT;
        double desiredZ = target.getZ();
        double dx = desiredX - this.getX();
        double dy = desiredY - this.getY();
        double dz = desiredZ - this.getZ();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > 0.25D) {
            double step = Math.min(dist, 1.6D) / dist;
            this.setPos(this.getX() + dx * step, this.getY() + dy * step, this.getZ() + dz * step);
        }
        this.setYRot((float) (Mth.atan2(dz, dx) * 180.0D / Math.PI) + 90.0F);

        double mouthX = this.getX();
        double mouthY = this.getY() + MOUTH_HEIGHT;
        double mouthZ = this.getZ();
        double horiz = Math.hypot(target.getX() - mouthX, target.getZ() - mouthZ);
        double mouthGap = target.getY() - mouthY;
        // 口器贴近猎物时开始咀嚼：对口器周围范围内的所有猎物造成伤害
        if (horiz < 7.0D && Math.abs(mouthGap) < 7.0D && this.stateTicks % 12 == 0) {
            double damage = this.getAttributeValue(Attributes.ATTACK_DAMAGE);
            double radius = CHEW_RADIUS;
            AABB area = new AABB(mouthX - radius, mouthY - radius, mouthZ - radius,
                mouthX + radius, mouthY + radius, mouthZ + radius);
            Vec3 mouth = new Vec3(mouthX, mouthY, mouthZ);
            for (LivingEntity living : this.level().getEntitiesOfClass(LivingEntity.class, area, this::canPreyOn)) {
                if (living.position().distanceToSqr(mouth) <= radius * radius) {
                    living.hurt(this.level().damageSources().mobAttack(this), (float) damage);
                    living.knockback(0.3D, living.getX() - mouthX, living.getZ() - mouthZ);
                }
            }
            this.chewHitCounter++;
            breakBlocksAround(mouthX, mouthY, mouthZ, 5.5D, 10);
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SQUID_INK, mouthX, mouthY, mouthZ,
                    12, 2.0D, 1.5D, 2.0D, 0.02D);
            }
        }
        if (this.stateTicks >= CHEW_DURATION) this.endAttack();
    }

    /** 第三式：口器蓄力后连续喷射有毒墨汁弹 */
    private void tickInkSpray() {
        this.stateTicks++;
        this.entityData.set(DATA_SPRAY_TICKS, Math.max(0, SPRAY_DURATION - this.stateTicks));
        LivingEntity target = this.getTarget();
        Vec3 mouth = this.position().add(0.0D, MOUTH_HEIGHT, 0.0D);
        if (this.stateTicks < 16) {
            // 蓄力：墨汁在口部聚集
            if (this.level() instanceof ServerLevel sl && this.stateTicks % 2 == 0) {
                sl.sendParticles(ParticleTypes.SQUID_INK, mouth.x, mouth.y, mouth.z,
                    6, 1.0D, 1.0D, 1.0D, 0.01D);
            }
        } else if (this.stateTicks % 6 == 0 && target != null && target.isAlive()) {
            Vec3 aim = target.getEyePosition().subtract(mouth).normalize();
            // 散布，使墨汁在海上形成一片墨幕而不是单点
            double spread = 0.10D;
            aim = aim.add((this.random.nextDouble() - 0.5D) * spread,
                    (this.random.nextDouble() - 0.5D) * spread,
                    (this.random.nextDouble() - 0.5D) * spread).normalize();
            Vec3 origin = mouth.add(aim.scale(2.0D));
            this.level().addFreshEntity(new TulomeroInkEntity(this.level(), this,
                origin.x, origin.y, origin.z, aim.x, aim.y, aim.z));
            this.sprayFireCounter++;
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SQUID_INK, origin.x, origin.y, origin.z,
                    10, 0.9D, 0.9D, 0.9D, 0.02D);
            }
        }
        if (this.stateTicks >= SPRAY_DURATION) this.endAttack();
    }

    /** 扫碎附近方块（排除基岩、屏障、命令方块、结构方块与流体） */
    private void breakBlocksAround(double cx, double cy, double cz, double radius, int maxCount) {
        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        RandomSource rng = this.random;
        int broken = 0;
        for (int attempt = 0; attempt < maxCount * 6 && broken < maxCount; attempt++) {
            int x = Mth.floor(cx + (rng.nextDouble() * 2.0D - 1.0D) * radius);
            int y = Mth.floor(cy + (rng.nextDouble() * 2.0D - 1.0D) * Math.min(radius, 4.0D));
            int z = Mth.floor(cz + (rng.nextDouble() * 2.0D - 1.0D) * radius);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = this.level().getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            Block block = state.getBlock();
            if (block == Blocks.BEDROCK || block == Blocks.BARRIER
                || block == Blocks.COMMAND_BLOCK || block == Blocks.STRUCTURE_BLOCK
                || block == Blocks.END_PORTAL_FRAME || block == Blocks.END_PORTAL) continue;
            serverLevel.destroyBlock(pos, false);
            broken++;
        }
    }

    private class TulomeroAttackGoal extends Goal {
        @Override
        public boolean canUse() {
            if (attackCooldown > 0) attackCooldown--;
            if (attackState != 0) return true;
            LivingEntity target = getTarget();
            return attackCooldown <= 0 && target != null && target.isAlive()
                && distanceTo(target) <= 94.0D && level().getDifficulty() != Difficulty.PEACEFUL;
        }

        @Override
        public boolean canContinueToUse() {
            return attackState != 0;
        }

        @Override
        public void tick() {
            switch (attackState) {
                case 1 -> tickTentacleStrike();
                case 2 -> tickChew();
                case 3 -> tickInkSpray();
                default -> {
                    LivingEntity target = getTarget();
                    if (target == null || !target.isAlive() || attackCooldown > 0) return;
                    // 距离近优先触手/咀嚼，中远距离优先墨汁；三式随机、无固定顺序
                    double dist = distanceTo(target);
                    int roll = random.nextInt(3);
                    if (dist > 26.0D) {
                        startAttack(roll == 0 ? 1 : 3);
                    } else {
                        startAttack(roll);
                    }
                }
            }
        }
    }

    /** 朝猎物（或附近随机点）游动；攻击动作期间暂停移动 */
    private class TulomeroSwimGoal extends Goal {
        private int wanderTicks = 0;
        private double wanderX, wanderY, wanderZ;

        TulomeroSwimGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return attackState == 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null && target.isAlive()) {
                double desiredY = attackState == 2 ? target.getY() - MOUTH_HEIGHT : target.getY();
                moveControl.setWantedPosition(target.getX(), desiredY, target.getZ(), 1.0D);
                return;
            }
            if (wanderTicks-- <= 0) {
                wanderTicks = 100 + random.nextInt(120);
                wanderX = getX() + (random.nextDouble() - 0.5D) * 48.0D;
                wanderZ = getZ() + (random.nextDouble() - 0.5D) * 48.0D;
                wanderY = Mth.clamp(getY() + (random.nextDouble() - 0.5D) * 8.0D,
                    level().getMinY() + 8, level().getSeaLevel() - 2);
            }
            moveControl.setWantedPosition(wanderX, wanderY, wanderZ, 0.6D);
        }
    }

    /** 所有猎物（远离陆地的玩家/村民/吸血鬼/狼人 + 石像鬼与家畜 + 海龙欧格娜）同等仇恨，就近选择；94 格追踪范围 */
    private class TulomeroTargetGoal extends TargetGoal {
        private LivingEntity found;

        TulomeroTargetGoal() {
            super(TulomeroEntity.this, false, true);
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (getTarget() != null && getTarget().isAlive()) return false;
            if (level().getDifficulty() == Difficulty.PEACEFUL) return false;
            int range = (int) getAttributeValue(Attributes.FOLLOW_RANGE);
            AABB box = new AABB(getX(), getY(), getZ(), getX(), getY(), getZ()).inflate(range);
            List<LivingEntity> candidates = level().getEntitiesOfClass(LivingEntity.class, box);
            LivingEntity best = null;
            double bestDist = Double.MAX_VALUE;
            for (LivingEntity living : candidates) {
                if (!canPreyOn(living)) continue;
                double d = living.distanceToSqr(TulomeroEntity.this);
                if (d > (double) range * range || d >= bestDist) continue;
                best = living;
                bestDist = d;
            }
            this.found = best;
            return best != null;
        }

        @Override
        public void start() {
            setTarget(this.found);
        }
    }

    /** 不依赖地面可走判定的水中移动控制 */
    private static class TulomeroMoveControl extends MoveControl {
        TulomeroMoveControl(PathfinderMob mob) {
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
            double accel = speed * 0.055D;
            this.mob.setDeltaMovement(this.mob.getDeltaMovement().add(
                dx / dist * accel, dy / dist * accel, dz / dist * accel));
            this.mob.setYRot(Mth.lerp(0.08F, this.mob.getYRot(),
                (float) (Mth.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F));
        }
    }
}
