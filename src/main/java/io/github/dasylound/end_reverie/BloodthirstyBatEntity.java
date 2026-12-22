package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 喋血蝙蝠：高级吸血鬼第二式召唤的蝙蝠。
 * 继承原版 {@link Bat} 复用飞行 AI 与模型/移速，生成时给予无限时长的「喋血」效果。
 * 带喋血效果时变为敌对生物（主动追击玩家/村民/铁傀儡，追踪 45、银甲保护目标降为 25），
 * 命中时吸血回血 0.25（受「抑制吸血」效果时停止）。
 * 数值：10 血 / 3 攻 / 攻速 0.8 / 追踪 45 / 移速复用原版蝙蝠 / 银克制走 {@link VampireTier#ADVANCED}。
 */
public class BloodthirstyBatEntity extends Bat {

    /** 攻击冷却（tick），按 ATTACK_SPEED=0.8 约 25 tick 一击 */
    private int attackCooldown = 0;
    /** 由已缔约的高级吸血鬼召唤时继承的契约玩家 UUID */
    private UUID alignedPlayerUUID;
    /** 由 /stop 指令继承的友方玩家 UUID */
    private final Set<UUID> friendlyPlayers = new HashSet<>();

    public BloodthirstyBatEntity(EntityType<? extends Bat> entityType, Level level) {
        super(entityType, level);
        // 原版蝙蝠服务端默认 resting=true（静止悬挂），喋血蝙蝠需保持飞行
        this.setResting(false);
        if (!level.isClientSide()) {
            this.addEffect(new MobEffectInstance(
                VampireEffects.BLOODTHIRST.getHolder().orElseThrow(),
                MobEffectInstance.INFINITE_DURATION));
        }
    }

    /** 10 血 / 3 攻 / 攻速 0.8 / 追踪 45；移速沿用原版蝙蝠（飞行由 AI 驱动，不设 MOVEMENT_SPEED） */
    public static AttributeSupplier.Builder createAttributes() {
        return Bat.createAttributes()
            .add(Attributes.MAX_HEALTH, 10.0D)
            .add(Attributes.ATTACK_DAMAGE, 3.0D)
            .add(Attributes.ATTACK_SPEED, 0.8D)
            .add(Attributes.FOLLOW_RANGE, 45.0D);
    }

    /** 是否处于喋血状态（带无限喋血效果） */
    public boolean isBloodthirsty() {
        return this.hasEffect(VampireEffects.BLOODTHIRST.getHolder().orElseThrow());
    }

    @Override
    protected void registerGoals() {
        this.targetSelector.addGoal(1, new SilverAwareTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(2, new SilverAwareTargetGoal<>(this, Villager.class, true));
        this.targetSelector.addGoal(3, new SilverAwareTargetGoal<>(this, IronGolem.class, true));
    }

    /**
     * 喋血激活且有目标时，覆写原版蝙蝠的随机漫游：保持飞行、主动朝目标飞并近战攻击。
     * 未激活或无目标时回退到原版蝙蝠飞行。
     */
    @Override
    protected void customServerAiStep(ServerLevel level) {
        LivingEntity target = this.getTarget();
        if (!this.isBloodthirsty() || target == null || !target.isAlive()) {
            super.customServerAiStep(level);
            return;
        }

        this.setResting(false);
        Vec3 toTarget = target.getEyePosition().subtract(this.position());
        double dist = toTarget.length();
        Vec3 dir = toTarget.normalize();
        // 与原版蝙蝠飞行速度量级一致
        Vec3 desired = dir.scale(0.45D);
        this.setDeltaMovement(this.getDeltaMovement().lerp(desired, 0.15D));
        this.setYRot((float) (Mth.atan2(dir.x, dir.z) * (180.0F / (float) Math.PI)));

        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }
        if (dist <= 1.8D && this.attackCooldown <= 0) {
            this.attackCooldown = Math.max(10, Mth.floor(20.0D / this.getAttributeValue(Attributes.ATTACK_SPEED)));
            this.swing(InteractionHand.MAIN_HAND);
            this.doHurtTarget((ServerLevel) this.level(), target);
        }
    }

    public void setAlignedPlayer(UUID alignedPlayerUUID) {
        this.alignedPlayerUUID = alignedPlayerUUID;
    }

    public void setFriendlyPlayers(Collection<UUID> friendlyPlayers) {
        this.friendlyPlayers.clear();
        this.friendlyPlayers.addAll(friendlyPlayers);
    }

    /** 是否归属该契约玩家 */
    public boolean isAlignedTo(UUID playerUUID) {
        return playerUUID != null && playerUUID.equals(this.alignedPlayerUUID);
    }

    /** 契约失效：回归野生，清除归属与 /stop 友方名单 */
    public void clearAllegiance() {
        this.alignedPlayerUUID = null;
        this.friendlyPlayers.clear();
        this.setTarget(null);
    }

    /** 是否为契约玩家或 /stop 标记的友方玩家（友方召唤物不得攻击或吸血） */
    public boolean isBoundPlayer(Entity entity) {
        return (this.alignedPlayerUUID != null && this.alignedPlayerUUID.equals(entity.getUUID()))
            || this.friendlyPlayers.contains(entity.getUUID());
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        VampireAllegiance.saveAlignedPlayer(output, this.alignedPlayerUUID);
        VampireAllegiance.saveFriendlyPlayers(output, this.friendlyPlayers);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.alignedPlayerUUID = VampireAllegiance.readAlignedPlayer(input);
        VampireAllegiance.readFriendlyPlayers(input, this.friendlyPlayers);
    }

    /** 命中玩家/村民时吸血 0.25；受「抑制吸血」效果时停止 */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (this.isBoundPlayer(target)) return false;
        boolean dealt = super.doHurtTarget(level, target);
        if (dealt && (target instanceof Player || target instanceof Villager)) {
            if (!this.hasEffect(VampireEffects.SUPPRESS_LIFESTEAL.getHolder().orElseThrow())) {
                this.heal(0.25F);
            }
        }
        return dealt;
    }

    /** 喋血蝙蝠不自然休眠落地，避免静止在地面 */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.BAT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BAT_DEATH;
    }
}
