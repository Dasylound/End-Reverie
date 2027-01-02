package io.github.dasylound.end_reverie;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 末影守卫：末影龙出场时随行的黑红重甲卫士。
 * 300 血、3 点攻击、每 2 秒 1 次攻击；处于龙息火焰范围内每秒回复 1 点生命。
 * 与末影龙共享击杀联动锁，见 {@link EndDragonEncounterRules}。
 */
public class EnderGuardianEntity extends Monster {

    /** 同步到客户端的锁血无敌护盾状态（由 {@link EndDragonEncounterRules} 按联动锁规则维护） */
    private static final EntityDataAccessor<Boolean> DATA_SHIELDED =
        SynchedEntityData.defineId(EnderGuardianEntity.class, EntityDataSerializers.BOOLEAN);

    public EnderGuardianEntity(EntityType<EnderGuardianEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SHIELDED, false);
    }

    public boolean isShielded() {
        return this.getEntityData().get(DATA_SHIELDED);
    }

    public void setShielded(boolean shielded) {
        if (this.getEntityData().get(DATA_SHIELDED) != shielded) {
            this.getEntityData().set(DATA_SHIELDED, shielded);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 300.0D)
            .add(Attributes.ARMOR, 12.0D)
            .add(Attributes.ATTACK_DAMAGE, 3.0D)
            .add(Attributes.ATTACK_SPEED, 0.5D)
            .add(Attributes.MOVEMENT_SPEED, 0.28D)
            .add(Attributes.FOLLOW_RANGE, 32.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.6D)
            .add(Attributes.STEP_HEIGHT, 1.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        EndDragonEncounterRules.onGuardianTick(this);
    }
}
