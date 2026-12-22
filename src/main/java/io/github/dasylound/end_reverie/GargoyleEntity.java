package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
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
    /** 白天石化时整体抬升 1.6 格：1.5 倍模型最低点约在实体原点下方 0.85 格，抬升后石像悬离地面约 0.75 格，平视可见完整足部 */
    private static final double PETRIFIED_LIFT = 1.6D;
    private int attackCooldown = 0;
    private static final String NBT_PETRIFIED_BLOCK = "PetrifiedBlockPlaced";
    private static final String NBT_PETRIFIED_LIFT = "PetrifiedLiftApplied";
    /** 白天是否已在脚底格放下可挖掘的石化方块 */
    private boolean petrifiedBlockPlaced = false;
    /** 本次石化是否已施加悬空抬升 */
    private boolean petrifiedLiftApplied = false;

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

    /** 是否处于白天石化状态（客户端渲染与服务端逻辑共用同一判定） */
    public boolean isPetrified() {
        return this.level().isBrightOutside();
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
                // 首次石化时抬升，让 1.5 倍模型的下缘悬离地面，避免与地面穿模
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
            // 白天石化：关闭 AI、取消重力、清零速度，原地定住；渲染由 GargoyleRenderer 切灰石贴图
            this.setNoAi(true);
            this.setNoGravity(true);
            this.setDeltaMovement(Vec3.ZERO);
            this.attackCooldown = 0;
        } else {
            if (!this.level().isClientSide() && this.petrifiedLiftApplied) {
                // 入夜还原为飞行实体：立刻升空到幻翼常用的盘旋高度（地面/海平面以上 20~31 格）
                this.launchToPhantomAltitude();
                this.petrifiedLiftApplied = false;
            }
            if (this.isNoAi()) this.setNoAi(false);
            this.setNoGravity(false);
            this.petrifiedBlockPlaced = false;
            if (this.attackCooldown > 0) this.attackCooldown--;
        }
        super.tick();
        // super.tick 中 moveControl 仍可能写入速度，石化态再强制清零一次确保完全定住
        if (this.isPetrified()) {
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    /**
     * 石化石像入夜还原为实体时立刻升空到幻翼常用巡航高度。
     * 原版幻翼的目标锚点位于目标上方 20~39 格，这里取地面/海平面以上 20~31 格，
     * 并给一个向上的初速度，让石像鬼直接在高空继续盘旋与俯冲，而不是贴地爬升。
     */
    private void launchToPhantomAltitude() {
        Level level = this.level();
        BlockPos pos = this.blockPosition();
        int groundY = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).getY();
        int baseY = Math.max(groundY, level.getSeaLevel());
        double targetY = baseY + 20.0D + this.random.nextInt(12);
        this.setPos(this.getX(), targetY, this.getZ());
        this.setDeltaMovement(0.0D, 1.0D, 0.0D);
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
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.petrifiedBlockPlaced = input.getBooleanOr(NBT_PETRIFIED_BLOCK, false);
        this.petrifiedLiftApplied = input.getBooleanOr(NBT_PETRIFIED_LIFT, false);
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
