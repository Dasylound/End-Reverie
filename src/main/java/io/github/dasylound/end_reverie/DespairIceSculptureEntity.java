package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.util.RandomSource;

/**
 * 绝望冰雕：冰原上的敌对冰雕巨像，攻击方式与铁傀儡相同（近身抡起双臂砸下并把人向上击飞）。
 * 数值：180 血 / 12 攻 / 0.4 移速 / 0.5 攻速（20 / 0.5 = 40 tick 一次）/ 80 格追踪 / 5 护甲 / 2.0 击退抗性。
 * 掉落：霜降石角，50% 概率（见 {@link DespairIceSculptureDropEvents}）。
 * 生成：冰原类群系（{@code #end_reverie:ice_wilds}）自然生成，每片冰原 1~2 只——
 * 附近 96 格内已有 2 只存活个体时不再生成；自定义放置规则不要求黑暗，白天也会在冰原表面出现。
 */
public class DespairIceSculptureEntity extends PathfinderMob {

    /** 铁傀儡式攻击动画持续 tick（与铁傀儡一致为 10 tick） */
    public static final int ATTACK_ANIM_TICKS = 10;
    /** 每片冰原（以 96 格半径计）最多同时存在的自然个体数 */
    public static final int MAX_PER_WILDS = 2;
    public static final double WILDS_RADIUS = 96.0D;

    /** 同步给客户端的攻击动画剩余 tick（用于渲染抬臂砸击） */
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICKS =
        SynchedEntityData.defineId(DespairIceSculptureEntity.class, EntityDataSerializers.INT);

    /** 攻击冷却（tick），按 ATTACK_SPEED 换算，防止 MeleeAttackGoal 20 tick 固定间隔绕过攻速 */
    private int attackCooldown;

    public DespairIceSculptureEntity(EntityType<? extends DespairIceSculptureEntity> entityType, Level level) {
        super(entityType, level);
    }

    /** 180 血 / 12 攻 / 0.4 移速 / 0.5 攻速 / 80 追踪 / 5 护甲 / 2.0 击退抗性 */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 180.0D)
            .add(Attributes.ATTACK_DAMAGE, 12.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.4D)
            .add(Attributes.ATTACK_SPEED, 0.5D)
            .add(Attributes.FOLLOW_RANGE, 80.0D)
            .add(Attributes.ARMOR, 5.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 2.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ATTACK_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SculptureAttackGoal(this, 1.0D, true));
        this.goalSelector.addGoal(2, new RandomStrollGoal(this, 0.65D));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        // 敌对玩家（创造 / 旁观不锁定）
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
            (candidate, level) -> candidate instanceof Player p && !p.isCreative() && !p.isSpectator() && p.isAlive()));
        // 被其他生物攻击时反击
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    /** 按 ATTACK_SPEED 换算两次攻击间隔：0.5 攻速 = 40 tick（2 秒） */
    public int getAttackIntervalTicks() {
        double speed = this.getAttributeValue(Attributes.ATTACK_SPEED);
        return speed > 0.0D ? Math.max(10, Mth.floor(20.0D / speed)) : 40;
    }

    /** 当前攻击动画剩余 tick（0 = 未攻击），客户端渲染读取 */
    public int getAttackAnimationTicks() {
        return this.entityData.get(DATA_ATTACK_TICKS);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            int anim = this.entityData.get(DATA_ATTACK_TICKS);
            if (anim > 0) {
                this.entityData.set(DATA_ATTACK_TICKS, anim - 1);
            }
            if (this.attackCooldown > 0) {
                this.attackCooldown--;
            }
            // 追踪范围 80 格：目标跑出 FOLLOW_RANGE 或已死亡即放弃
            LivingEntity target = this.getTarget();
            if (target != null) {
                double range = this.getAttributeValue(Attributes.FOLLOW_RANGE);
                if (!target.isAlive() || this.distanceToSqr(target) > range * range) {
                    this.setTarget(null);
                }
            }
        }
    }

    /**
     * 铁傀儡式攻击：播放 10 tick 抬臂砸击动画，按 ATTACK_DAMAGE(12) 造成近战伤害；
     * 命中后把目标的垂直速度加上 0.4 × (1 - 目标击退抗性)，即原版铁傀儡的上抛击飞。
     */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (this.attackCooldown > 0) {
            return false;
        }
        this.entityData.set(DATA_ATTACK_TICKS, ATTACK_ANIM_TICKS);
        level.broadcastEntityEvent(this, (byte) 4);
        float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        DamageSource source = this.damageSources().mobAttack(this);
        boolean hit = target.hurtServer(level, source, damage);
        if (hit && target instanceof LivingEntity living) {
            double resist = Math.max(0.0D, 1.0D - living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            living.setDeltaMovement(living.getDeltaMovement().add(0.0D, 0.4D * resist, 0.0D));
            EnchantmentHelper.doPostAttackEffects(level, target, source);
        }
        this.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 0.95F);
        level.sendParticles(ParticleTypes.SNOWFLAKE,
            target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
            12, 0.35D, 0.35D, 0.35D, 0.03D);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
            target.getX(), target.getY() + 0.3D, target.getZ(),
            8, 0.3D, 0.2D, 0.3D, 0.05D);
        this.attackCooldown = this.getAttackIntervalTicks();
        return hit;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                this.getX(), this.getY() + this.getBbHeight() * 0.55D, this.getZ(),
                6, 0.3D, 0.4D, 0.3D, 0.05D);
        }
        return hurt;
    }

    /**
     * 自然生成规则：冰原类群系（由 biome modifier 限定）的地表，白天夜晚均可生成；
     * 附近 96 格内已有 2 只存活个体时不再生成，保证每片冰原 1~2 只。
     * 刷怪蛋 / 指令 / 刷怪笼等非自然生成不受限。
     */
    public static boolean checkSpawnRules(EntityType<DespairIceSculptureEntity> type,
                                          ServerLevelAccessor level, EntitySpawnReason reason,
                                          BlockPos pos, RandomSource random) {
        if (reason != EntitySpawnReason.NATURAL) {
            return true;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        if (!below.isSolid()) {
            return false;
        }
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        if (level instanceof ServerLevel server) {
            // 纯查询已加载实体，不触发区块加载
            AABB area = new AABB(pos).inflate(WILDS_RADIUS);
            int nearby = server.getEntitiesOfClass(DespairIceSculptureEntity.class, area, Entity::isAlive).size();
            if (nearby >= MAX_PER_WILDS) {
                return false;
            }
        }
        return true;
    }

    /**
     * 自然生成最终把关：一群一次可能刷 1~2 只，逐只结算时若附近 96 格内已有 2 只存活个体，
     * 取消多出来的这一只，严格保证每片冰原最多 2 只。
     */
    public static void onFinalizeSpawn(net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn event) {
        if (event.getEntity().getType() != EndReverie.DESPAIR_ICE_SCULPTURE.get()) return;
        if (event.getSpawnReason() != EntitySpawnReason.NATURAL) return;
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        AABB area = event.getEntity().getBoundingBox().inflate(WILDS_RADIUS);
        int nearby = 0;
        for (DespairIceSculptureEntity other : level.getEntitiesOfClass(DespairIceSculptureEntity.class, area, Entity::isAlive)) {
            if (other != event.getEntity()) {
                nearby++;
            }
        }
        if (nearby >= MAX_PER_WILDS) {
            event.setSpawnCancelled(true);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.GLASS_HIT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.GLASS_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.GLASS_BREAK;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.IRON_GOLEM_STEP, 0.35F, 1.2F);
    }

    /** 近战 Goal：冷却由 {@link #doHurtTarget} 里的 attackCooldown 按攻速控制 */
    private static final class SculptureAttackGoal extends MeleeAttackGoal {
        private SculptureAttackGoal(PathfinderMob mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
            super(mob, speedModifier, followingTargetEvenIfNotSeen);
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!(this.mob instanceof DespairIceSculptureEntity sculpture)) {
                return;
            }
            if (sculpture.attackCooldown > 0 || !this.canPerformAttack(target)) {
                return;
            }
            if (sculpture.doHurtTarget((ServerLevel) this.mob.level(), target)) {
                this.resetAttackCooldown();
            }
        }
    }
}
