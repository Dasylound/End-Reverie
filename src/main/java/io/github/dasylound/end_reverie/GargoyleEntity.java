package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 石像鬼：继承原版 {@link Phantom} 复用幻翼式飞行移动/盘旋/俯冲 AI 与翅膀动画状态机，
 * 换成独立模型、贴图与数值。
 *
 * 数值：80 血 / 13 攻 / 6 护甲 / 0.31 移速 / 0.7 击退抗性 / 追踪 26 / 攻击间隔 1.2 秒（24 tick）。
 *
 * 白天石化（`level.isBrightOutside()`）：服务端把实体替换为可挖掘的 {@link PetrifiedGargoyleBlock}
 * 石雕方块（保存朝向、渲染复用灰石版模型与贴图）；玩家可破坏该方块（掉落圆石，不复活），
 * 若一直未被破坏则入夜由方块实体还原为石像鬼实体恢复幻翼飞行与攻击。
 * 目标选择改为基于 FOLLOW_RANGE(26) 的最近玩家追踪。
 */
public class GargoyleEntity extends Phantom {

    /** 攻击间隔 1.2 秒 = 24 tick */
    private static final int ATTACK_INTERVAL = 24;
    private int attackCooldown = 0;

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
            // 白天石化：服务端把实体替换为可挖掘的石化石像鬼方块，随后自身移除
            if (!this.level().isClientSide()) {
                if (this.petrifyIntoBlock()) return;
            }
            // 客户端或放置失败时兜底：关闭 AI、取消重力、清零速度，原地悬停定住
            this.setNoAi(true);
            this.setNoGravity(true);
            this.setDeltaMovement(Vec3.ZERO);
            this.attackCooldown = 0;
        } else {
            if (this.isNoAi()) this.setNoAi(false);
            this.setNoGravity(false);
            if (this.attackCooldown > 0) this.attackCooldown--;
        }
        super.tick();
        // super.tick 中 moveControl 仍可能写入速度，石化态再强制清零一次确保完全定住
        if (this.isPetrified()) {
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    /**
     * 白天把石像鬼实体转成 {@link PetrifiedGargoyleBlock} 方块。
     * 放置位置取脚底所在格；若该格不可替换（例如正卡在实心方块里）则放弃转换，返回 false 由调用方走兜底定住。
     * 转换成功后把朝向写入方块实体并同步到客户端，然后移除本实体。
     */
    private boolean petrifyIntoBlock() {
        Level level = this.level();
        BlockPos pos = this.blockPosition();
        BlockState current = level.getBlockState(pos);
        if (!current.canBeReplaced()) return false;

        BlockState state = EndReverie.PETRIFIED_GARGOYLE.get().defaultBlockState();
        if (!level.setBlock(pos, state, 3)) return false;
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof PetrifiedGargoyleBlockEntity petrified) {
            petrified.setYRot(this.getYRot());
            level.sendBlockUpdated(pos, state, state, 3);
        }
        this.discard();
        return true;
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
