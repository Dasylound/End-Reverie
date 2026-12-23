package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 狼人：成群出没的狂暴人形怪物。
 * 数值：60 血 / 8 爪击伤害 / 0.37 移速 / 0.7 攻速 / 追踪 32 / 护甲 2 / 击退抗性 1.0。
 * 仅自然刷新在「该隐墓地」群系（end_reverie:cain_graveyard），每次 4~6 只成群出现（见 add_werewolf_spawn.json），
 * 且远离该隐族城堡（≥112 格）、同组个体间距 ≥10 格、组间中心 ≥56 格（见 WerewolfPopulation）。
 * 目标：吸血鬼（下级/高级）拥有最高仇恨，追踪范围内出现吸血鬼时优先锁定；
 * 否则攻击范围内所有非狼人生物（包括玩家、怪物、村民与动物），同类互不攻击。
 * 两种近战攻击：
 * 1. 抬起爪子爪击：左右手交替挥击（参考下级吸血鬼），8 点伤害（ATTACK_DAMAGE）。
 * 2. 张嘴撕咬：同步客户端张嘴动画，造成 11 点伤害。
 * 两种攻击各占约一半概率，共用 0.7 攻速的攻击冷却。
 */
public class WerewolfEntity extends PathfinderMob {

    /** 张嘴撕咬的固定伤害 */
    private static final float BITE_DAMAGE = 11.0F;
    /** 撕咬动画持续 tick（客户端由 DATA_BITE_TICKS 驱动上半身前倾与张嘴闭合） */
    private static final int BITE_ANIM_TICKS = 14;
    /** 爪击动画持续 tick（客户端由 DATA_CLAW_TICKS 驱动整臂协同挥出） */
    private static final int CLAW_ANIM_TICKS = 14;
    /** 撕咬触发概率（其余为爪击） */
    private static final float BITE_CHANCE = 0.45F;

    /** 同步给客户端的张嘴动画剩余 tick */
    private static final EntityDataAccessor<Integer> DATA_BITE_TICKS =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.INT);
    /** 同步给客户端的爪击动画剩余 tick */
    private static final EntityDataAccessor<Integer> DATA_CLAW_TICKS =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.INT);
    /** 本次爪击是否由左臂挥出 */
    private static final EntityDataAccessor<Boolean> DATA_CLAW_LEFT =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.BOOLEAN);

    public WerewolfEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    /** 60 血 / 8 攻 / 0.37 移速 / 0.7 攻速 / 追踪 32 / 护甲 2 / 击退抗性 1.0 */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 60.0D)
            .add(Attributes.ATTACK_DAMAGE, 8.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.37D)
            .add(Attributes.ATTACK_SPEED, 0.7D)
            .add(Attributes.FOLLOW_RANGE, 32.0D)
            .add(Attributes.ARMOR, 2.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BITE_TICKS, 0);
        builder.define(DATA_CLAW_TICKS, 0);
        builder.define(DATA_CLAW_LEFT, true);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WerewolfAttackGoal(this, 1.0D, false));
        this.goalSelector.addGoal(2, new RandomStrollGoal(this, 0.8D));
        // 最高仇恨：吸血鬼（下级/高级）。范围内存活吸血鬼时只锁定吸血鬼，其余目标全部让位；
        // 无吸血鬼时攻击范围内所有非狼人生物（玩家、怪物、村民、动物等），同类互不攻击。
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class,
            10, true, false, (candidate, level) -> {
                if (candidate instanceof WerewolfEntity) return false;
                if (isVampire(candidate)) return true;
                return !hasNearbyVampire(this, level);
            }));
    }

    /** 是否为吸血鬼（下级或高级） */
    private static boolean isVampire(LivingEntity entity) {
        return entity instanceof LowerVampireEntity || entity instanceof AdvancedVampireEntity;
    }

    /** 追踪范围内是否存在吸血鬼（对狼人拥有最高仇恨） */
    private static boolean hasNearbyVampire(LivingEntity mob, ServerLevel level) {
        double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
        AABB box = new AABB(mob.getX() - range, mob.getY() - range, mob.getZ() - range,
            mob.getX() + range, mob.getY() + range, mob.getZ() + range);
        return !level.getEntitiesOfClass(LivingEntity.class, box, WerewolfEntity::isVampire).isEmpty();
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            if (this.entityData.get(DATA_BITE_TICKS) > 0) {
                this.entityData.set(DATA_BITE_TICKS, this.entityData.get(DATA_BITE_TICKS) - 1);
            }
            if (this.entityData.get(DATA_CLAW_TICKS) > 0) {
                this.entityData.set(DATA_CLAW_TICKS, this.entityData.get(DATA_CLAW_TICKS) - 1);
            }
        }
    }

    /** 开始张嘴撕咬动画（服务端调用，同步给客户端：胸腰前倾 + 头/下颚/颈/耳整组张嘴闭合） */
    private void startBite() {
        this.entityData.set(DATA_CLAW_TICKS, 0);
        this.entityData.set(DATA_BITE_TICKS, BITE_ANIM_TICKS);
    }

    /** 开始爪击动画（服务端调用，同步给客户端：肩/大臂/小臂/爪整组协同挥出） */
    private void startClaw(boolean left) {
        this.entityData.set(DATA_BITE_TICKS, 0);
        this.entityData.set(DATA_CLAW_LEFT, left);
        this.entityData.set(DATA_CLAW_TICKS, CLAW_ANIM_TICKS);
    }

    /** 是否正在张嘴（渲染器/模型读取） */
    public boolean isBiting() {
        return this.entityData.get(DATA_BITE_TICKS) > 0;
    }

    /** 张嘴开合度 0→1→0（驱动上身后倾/前倾与下颌张合） */
    public float getBiteOpen(float partialTick) {
        int ticks = this.entityData.get(DATA_BITE_TICKS);
        if (ticks <= 0) return 0.0F;
        float progress = 1.0F - (ticks - partialTick) / (float) BITE_ANIM_TICKS;
        return Mth.clamp((float) Math.sin(progress * Math.PI), 0.0F, 1.0F);
    }

    /** 爪击挥出进度 0→1（驱动整臂协同抬起、下挥、收回） */
    public float getClawProgress(float partialTick) {
        int ticks = this.entityData.get(DATA_CLAW_TICKS);
        if (ticks <= 0) return 0.0F;
        return Mth.clamp(1.0F - (ticks - partialTick) / (float) CLAW_ANIM_TICKS, 0.0F, 1.0F);
    }

    /** 本次爪击是否由左臂挥出 */
    public boolean isClawLeft() {
        return this.entityData.get(DATA_CLAW_LEFT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.HOGLIN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.HOGLIN_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        this.playSound(SoundEvents.WOLF_STEP, 0.15F, 1.0F);
    }

    /**
     * 近战攻击目标：按攻速 0.7 触发，随机二选一。
     * 爪击走原版 doHurtTarget（8 点 + 左右手交替挥击），撕咬走 11 点单独结算并同步张嘴动画。
     */
    private static class WerewolfAttackGoal extends MeleeAttackGoal {
        private InteractionHand nextHand = InteractionHand.MAIN_HAND;

        private WerewolfAttackGoal(PathfinderMob mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
            super(mob, speedModifier, followingTargetEvenIfNotSeen);
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!this.canPerformAttack(target)) return;
            this.resetAttackCooldown();
            WerewolfEntity wolf = (WerewolfEntity) this.mob;
            if (wolf.random.nextFloat() < BITE_CHANCE) {
                // 张嘴撕咬：11 点伤害，同步张嘴动画
                wolf.startBite();
                wolf.swing(InteractionHand.MAIN_HAND);
                if (this.mob.level() instanceof ServerLevel server) {
                    target.hurt(server.damageSources().mobAttack(wolf), BITE_DAMAGE);
                    server.playSound(null, wolf.blockPosition(), SoundEvents.FOX_BITE,
                        wolf.getSoundSource(), 1.0F, 0.85F);
                }
            } else {
                // 抬爪爪击：8 点伤害，肩/大臂/小臂/爪整组协同挥出，左右手交替
                boolean left = this.nextHand == InteractionHand.MAIN_HAND;
                wolf.startClaw(left);
                wolf.doHurtTarget((ServerLevel) this.mob.level(), target);
                this.nextHand = left ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            }
        }
    }
}
