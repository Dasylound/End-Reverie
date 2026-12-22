package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 石像鬼：继承原版 {@link Phantom} 复用幻翼式飞行移动/盘旋/俯冲 AI 与翅膀动画状态机，
 * 换成独立模型、贴图与数值。
 *
 * 数值：80 血 / 13 攻 / 6 护甲 / 0.31 移速 / 0.7 击退抗性 / 追踪 26 / 攻击间隔 1.2 秒（24 tick）。
 *
 * 白天石化（`level.isBrightOutside()`）：服务端在脚底格放置可挖掘的 {@link PetrifiedGargoyleBlock}
 * 隐形石雕方块，实体本身保留并用 {@link GargoyleRenderer} 正常渲染灰石贴图（不可拾取、免疫所有伤害、定住）；
 * 玩家左键实际挖的是方块（掉落圆石，挖掉后石像鬼实体随之永久移除，不复活）；
 * 若一直未被破坏则入夜由方块实体移除方块，本实体恢复幻翼飞行与攻击。
 * 目标选择改为基于 FOLLOW_RANGE(26) 的最近玩家追踪。
 */
public class GargoyleEntity extends Phantom {

    /** 攻击间隔 1.2 秒 = 24 tick */
    private static final int ATTACK_INTERVAL = 24;
    /** 新版 bbmodel 已把足底对齐实体原点 y=0，白天石化贴地放置即可，无需额外抬升 */
    private static final double PETRIFIED_LIFT = 0.0D;
    /** 螺旋升空最长持续 120 tick（约 6 秒），到达目标高度后提前结束 */
    private static final int MAX_ASCEND_TICKS = 120;
    /** 同步给客户端，用于升空阶段加快并加大翅膀扑扇 */
    private static final EntityDataAccessor<Boolean> DATA_ASCENDING =
        SynchedEntityData.defineId(GargoyleEntity.class, EntityDataSerializers.BOOLEAN);

    private int attackCooldown = 0;
    private static final String NBT_PETRIFIED_BLOCK = "PetrifiedBlockPlaced";
    private static final String NBT_PETRIFIED_LIFT = "PetrifiedLiftApplied";
    private static final String NBT_ASCENDING = "Ascending";
    private static final String NBT_ASCEND_TARGET_Y = "AscendTargetY";
    private static final String NBT_ASCEND_CENTER_X = "AscendCenterX";
    private static final String NBT_ASCEND_CENTER_Z = "AscendCenterZ";
    private static final String NBT_ASCEND_ANGLE = "AscendAngle";
    private static final String NBT_ASCEND_TICKS = "AscendTicks";
    /** 白天是否已在脚底格放下可挖掘的石化方块 */
    private boolean petrifiedBlockPlaced = false;
    /** 本次石化是否已施加悬空抬升 */
    private boolean petrifiedLiftApplied = false;
    /** 入夜后是否正处于螺旋升空阶段 */
    private boolean ascending = false;
    private double ascendTargetY;
    private double ascendCenterX;
    private double ascendCenterZ;
    private float ascendAngle;
    private int ascendTicks;

    public GargoyleEntity(EntityType<? extends Phantom> entityType, Level level) {
        super(entityType, level);
    }

    /** 80 血 / 13 攻 / 6 护甲 / 0.31 移速 / 0.7 击退抗性 / 追踪 26 / 攻速 1.2 */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 80.0D)
            .add(Attributes.ATTACK_DAMAGE, 13.0D)
            .add(Attributes.ARMOR, 6.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.31D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.7D)
            .add(Attributes.FOLLOW_RANGE, 26.0D)
            .add(Attributes.ATTACK_SPEED, 1.2D);
    }

    /**
     * 碰撞箱固定为 EntityType 注册的 1.8×3.0（原版 1.2×2.0 的 1.5 倍），
     * 覆写以屏蔽父类 Phantom 依据 phantomSize synched data 再缩放尺寸的逻辑。
     */
    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return this.getType().getDimensions();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ASCENDING, false);
    }

    /** 是否处于白天石化状态（客户端渲染与服务端逻辑共用同一判定） */
    public boolean isPetrified() {
        return this.level().isBrightOutside();
    }

    /** 是否正在盘旋升空（客户端渲染器读取以强化扑扇动画） */
    public boolean isAscending() {
        return this.entityData.get(DATA_ASCENDING);
    }

    /**
     * 幻翼在 onSyncedDataUpdated 里会用「6 + phantomSize」重设攻击力（finalizeSpawn 中 setPhantomSize(0) 会触发），
     * 这里在其后把攻击力强制维持为 13，避免被覆盖成 6。
     */
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (this.level() != null && !this.level().isClientSide() && this.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
            this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(13.0D);
        }
    }

    /**
     * 刷怪蛋放置时不要用原版幻翼的「锚点仅在头顶 5 格」贴地盘旋逻辑：
     * 非石化状态直接走螺旋升空动画，避免刚放出时贴着方块边缘盘旋、旋转抽搐。
     */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData);
        if (!this.level().isClientSide()) {
            if (this.isPetrified()) {
                this.setXRot(0.0F);
                this.setYBodyRot(this.getYRot());
                this.setYHeadRot(this.getYRot());
            } else {
                this.beginAscend();
            }
        }
        return data;
    }

    /**
     * 保留幻翼全套飞行/盘旋/俯冲 Goal（goalSelector 由 super 注册），
     * 仅把目标选择替换为基于 FOLLOW_RANGE(26) 的最近玩家追踪（原版幻翼目标硬编码 64 格）。
     */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.targetSelector.removeAllGoals(goal -> true);
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        if (this.isPetrified()) {
            if (!this.level().isClientSide()) {
                if (this.ascending) this.cancelAscend();
                // 首次石化时记录标记（新版模型足底已在 y=0，贴地放置；入夜据此触发螺旋升空）
                if (!this.petrifiedLiftApplied) {
                    this.setPos(this.getX(), this.getY() + PETRIFIED_LIFT, this.getZ());
                    this.petrifiedLiftApplied = true;
                }
                if (this.petrifiedBlockPlaced) {
                    // 石化方块被挖掉 => 永久消灭这只石像鬼，不复活
                    if (!(this.level().getBlockState(this.blockPosition()).getBlock() instanceof PetrifiedGargoyleBlock)) {
                        this.discard();
                        return;
                    }
                } else {
                    this.placePetrifiedBlock();
                }
            }
            // 白天石化：关闭 AI、取消重力、清零速度与姿态，原地定住；渲染由 GargoyleRenderer 切灰石贴图
            this.setNoAi(true);
            this.setNoGravity(true);
            this.setDeltaMovement(Vec3.ZERO);
            this.setXRot(0.0F);
            this.setYBodyRot(this.getYRot());
            this.setYHeadRot(this.getYRot());
            this.attackCooldown = 0;
        } else {
            if (!this.level().isClientSide() && this.petrifiedLiftApplied) {
                // 入夜还原为飞行实体：开始螺旋盘旋升空动画，而非瞬间传送
                this.petrifiedLiftApplied = false;
                this.beginAscend();
            }
            if (this.ascending) {
                if (!this.level().isClientSide()) this.tickAscend();
            } else {
                if (this.isNoAi()) this.setNoAi(false);
                this.setNoGravity(false);
            }
            this.petrifiedBlockPlaced = false;
            if (this.attackCooldown > 0) this.attackCooldown--;
        }
        super.tick();
        // super.tick 中 moveControl 仍可能写入速度，石化态再强制清零一次确保完全定住
        if (this.isPetrified()) {
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    /** 入夜苏醒：进入螺旋升空状态，目标高度为地面/海平面以上 20~31 格（原版幻翼巡航高度） */
    private void beginAscend() {
        Level level = this.level();
        BlockPos pos = this.blockPosition();
        int groundY = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).getY();
        this.ascendTargetY = Math.max(groundY, level.getSeaLevel()) + 20.0D + this.random.nextInt(12);
        this.ascendCenterX = this.getX();
        this.ascendCenterZ = this.getZ();
        this.ascendAngle = this.getYRot() * Mth.DEG_TO_RAD;
        this.ascendTicks = 0;
        this.ascending = true;
        this.setNoAi(true);
        this.setNoGravity(true);
        this.entityData.set(DATA_ASCENDING, true);
    }

    /** 每 tick 沿缓慢扩张的螺旋轨迹平滑爬升，并转向飞行切线方向；到达高度后交回幻翼 AI 盘旋 */
    private void tickAscend() {
        this.ascendTicks++;
        float t = Math.min(1.0F, this.ascendTicks / (float) MAX_ASCEND_TICKS);
        float radius = 0.6F + 3.4F * t;
        this.ascendAngle += 0.10F;
        double targetX = this.ascendCenterX + Math.cos(this.ascendAngle) * radius;
        double targetZ = this.ascendCenterZ + Math.sin(this.ascendAngle) * radius;
        double vx = (targetX - this.getX()) * 0.18D;
        double vz = (targetZ - this.getZ()) * 0.18D;
        double dy = this.ascendTargetY - this.getY();
        double vy = Mth.clamp(dy * 0.075D, 0.08D, 0.45D);
        this.setDeltaMovement(vx, vy, vz);
        this.setYRot(Mth.wrapDegrees(this.ascendAngle * Mth.RAD_TO_DEG));
        this.setXRot(Mth.clamp((float) (-vy * 18.0F), -18.0F, 8.0F));
        if (dy <= 0.35D || this.ascendTicks >= MAX_ASCEND_TICKS) {
            this.finishAscend();
        }
    }

    private void finishAscend() {
        this.ascending = false;
        this.entityData.set(DATA_ASCENDING, false);
        this.setNoAi(false);
        this.setNoGravity(false);
        Vec3 vel = this.getDeltaMovement();
        this.setDeltaMovement(vel.x, 0.0D, vel.z);
    }

    private void cancelAscend() {
        this.ascending = false;
        this.entityData.set(DATA_ASCENDING, false);
    }

    /**
     * 白天在脚底格放下可挖掘的 {@link PetrifiedGargoyleBlock} 隐形方块，使玩家左键能挖到石像。
     * 不移除实体：灰石外观继续由常规实体渲染管线绘制，避免方块实体负缩放带来的全黑/透视问题。
     * 若脚底格不可替换（例如正卡在实心方块里），本 tick 不放，下 tick 再试。
     */
    private void placePetrifiedBlock() {
        Level level = this.level();
        BlockPos pos = this.blockPosition();
        BlockState current = level.getBlockState(pos);
        if (!current.canBeReplaced()) return;

        BlockState state = EndReverie.PETRIFIED_GARGOYLE.get().defaultBlockState();
        if (!level.setBlock(pos, state, 3)) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof PetrifiedGargoyleBlockEntity petrified) {
            petrified.setYRot(this.getYRot());
            level.sendBlockUpdated(pos, state, state, 3);
        }
        this.petrifiedBlockPlaced = true;
    }

    /** 保存石化状态，避免白天存档重载后重复抬升或丢失「方块被挖即消灭」的追踪 */
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean(NBT_PETRIFIED_BLOCK, this.petrifiedBlockPlaced);
        output.putBoolean(NBT_PETRIFIED_LIFT, this.petrifiedLiftApplied);
        output.putBoolean(NBT_ASCENDING, this.ascending);
        if (this.ascending) {
            output.putDouble(NBT_ASCEND_TARGET_Y, this.ascendTargetY);
            output.putDouble(NBT_ASCEND_CENTER_X, this.ascendCenterX);
            output.putDouble(NBT_ASCEND_CENTER_Z, this.ascendCenterZ);
            output.putFloat(NBT_ASCEND_ANGLE, this.ascendAngle);
            output.putInt(NBT_ASCEND_TICKS, this.ascendTicks);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.petrifiedBlockPlaced = input.getBooleanOr(NBT_PETRIFIED_BLOCK, false);
        this.petrifiedLiftApplied = input.getBooleanOr(NBT_PETRIFIED_LIFT, false);
        this.ascending = input.getBooleanOr(NBT_ASCENDING, false);
        if (this.ascending) {
            this.ascendTargetY = input.getDoubleOr(NBT_ASCEND_TARGET_Y, this.getY());
            this.ascendCenterX = input.getDoubleOr(NBT_ASCEND_CENTER_X, this.getX());
            this.ascendCenterZ = input.getDoubleOr(NBT_ASCEND_CENTER_Z, this.getZ());
            this.ascendAngle = input.getFloatOr(NBT_ASCEND_ANGLE, this.getYRot() * Mth.DEG_TO_RAD);
            this.ascendTicks = input.getIntOr(NBT_ASCEND_TICKS, 0);
            this.setNoAi(true);
            this.setNoGravity(true);
            this.entityData.set(DATA_ASCENDING, true);
        }
    }

    /** 白天石化时不可被鼠标拾取，让左键射线直接命中脚底的可挖掘石像方块 */
    @Override
    public boolean isPickable() {
        return !this.isPetrified();
    }

    /** 白天免疫所有来源的伤害（玩家、生物、摔落、火焰、药水等）；入夜正常受伤 */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isPetrified()) return false;
        return super.hurtServer(level, source, amount);
    }

    /** 俯冲撞击命中时按 1.2 秒间隔节流，伤害走 ATTACK_DAMAGE(13) */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (this.attackCooldown > 0) return false;
        boolean dealt = super.doHurtTarget(level, target);
        if (dealt) this.attackCooldown = ATTACK_INTERVAL;
        return dealt;
    }

    /** 石像鬼石化后常驻，不因玩家远离而消失 */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PHANTOM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.STONE_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.STONE_BREAK;
    }
}
