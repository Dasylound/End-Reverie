package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 狼人：成群出没的狂暴人形怪物。
 * 数值：60 血 / 8 爪击伤害 / 0.37 移速 / 0.7 攻速 / 追踪 32 / 护甲 2 / 击退抗性 1.0。
 * 自然生成时 4~6 只成群出现（刷怪蛋仍为单只）。
 * 目标：追踪范围内所有非狼人生物（包括玩家、怪物、村民与动物），同类互不攻击。
 * 两种近战攻击：
 * 1. 抬起爪子爪击：左右手交替挥击（参考下级吸血鬼），8 点伤害（ATTACK_DAMAGE）。
 * 2. 张嘴撕咬：同步客户端张嘴动画，造成 11 点伤害。
 * 两种攻击各占约一半概率，共用 0.7 攻速的攻击冷却。
 */
public class WerewolfEntity extends PathfinderMob {

    /** 张嘴撕咬的固定伤害 */
    private static final float BITE_DAMAGE = 11.0F;
    /** 撕咬张嘴动画持续 tick（客户端由 DATA_BITE_TICKS 驱动） */
    private static final int BITE_ANIM_TICKS = 14;
    /** 撕咬触发概率（其余为爪击） */
    private static final float BITE_CHANCE = 0.45F;

    /** 同步给客户端的张嘴动画剩余 tick */
    private static final EntityDataAccessor<Integer> DATA_BITE_TICKS =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.INT);

    /** 防止自然成群生成时递归扩群 */
    private boolean packSpawned = false;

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
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WerewolfAttackGoal(this, 1.0D, false));
        this.goalSelector.addGoal(2, new RandomStrollGoal(this, 0.8D));
        // 追踪范围内所有非狼人生物：LivingEntity 覆盖玩家、怪物、村民、动物等
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class,
            10, true, false, (candidate, level) -> !(candidate instanceof WerewolfEntity)));
    }

    /** 自然生成时扩展成 4~6 只一群；刷怪蛋/命令等其他来源保持单只 */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData);
        if (reason == EntitySpawnReason.NATURAL && !this.packSpawned && level instanceof ServerLevel server) {
            this.packSpawned = true;
            int extra = 3 + this.random.nextInt(3); // 额外 3~5 只，总计 4~6 只
            for (int i = 0; i < extra; i++) {
                double angle = this.random.nextDouble() * Math.PI * 2.0D;
                double dist = 2.0D + this.random.nextDouble() * 3.0D;
                int x = Mth.floor(this.getX() + Math.cos(angle) * dist);
                int z = Mth.floor(this.getZ() + Math.sin(angle) * dist);
                int y = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos foot = new BlockPos(x, y - 1, z);
                if (!server.getBlockState(foot).isSolid()) continue;
                WerewolfEntity member = new WerewolfEntity(EndReverie.WEREWOLF.get(), server);
                member.setPos(x + 0.5D, y, z + 0.5D);
                member.setYRot(this.getYRot());
                member.packSpawned = true;
                server.addFreshEntity(member);
            }
        }
        return data;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide() && this.entityData.get(DATA_BITE_TICKS) > 0) {
            this.entityData.set(DATA_BITE_TICKS, this.entityData.get(DATA_BITE_TICKS) - 1);
        }
    }

    /** 开始张嘴撕咬动画（服务端调用，同步给客户端） */
    private void startBite() {
        this.entityData.set(DATA_BITE_TICKS, BITE_ANIM_TICKS);
    }

    /** 是否正在张嘴（渲染器/模型读取） */
    public boolean isBiting() {
        return this.entityData.get(DATA_BITE_TICKS) > 0;
    }

    /** 张嘴开合度 0→1→0（供后续独立模型的下颌动画使用） */
    public float getBiteOpen(float partialTick) {
        int ticks = this.entityData.get(DATA_BITE_TICKS);
        if (ticks <= 0) return 0.0F;
        float progress = 1.0F - (ticks - partialTick) / (float) BITE_ANIM_TICKS;
        return Mth.clamp((float) Math.sin(progress * Math.PI), 0.0F, 1.0F);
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
                // 抬爪爪击：8 点伤害，左右手交替挥击（参考下级吸血鬼）
                wolf.swing(this.nextHand);
                wolf.doHurtTarget((ServerLevel) this.mob.level(), target);
                this.nextHand = (this.nextHand == InteractionHand.MAIN_HAND)
                    ? InteractionHand.OFF_HAND
                    : InteractionHand.MAIN_HAND;
            }
        }
    }
}
