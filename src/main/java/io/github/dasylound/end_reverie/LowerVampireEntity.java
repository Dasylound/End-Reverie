package io.github.dasylound.end_reverie;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 下级吸血鬼：被银套装克制的人形怪物。
 * - 攻击玩家与村民
 * - 攻击命中时吸血（回复自身 0.25 点生命值），受「抑制吸血」效果时停止
 * - 目标穿齐银甲时：追踪范围 45→10、攻速 1.0→0.5、荆棘 II 反伤
 * 伤害加成、银甲吸收、抑制吸血施加、荆棘反伤等逻辑见 {@link VampireEvents}。
 */
public class LowerVampireEntity extends PathfinderMob {
    /** 由已缔约的高级吸血鬼召唤时继承的契约玩家 UUID，null 表示普通敌对召唤物 */
    private UUID alignedPlayerUUID;
    /** 由 /stop 指令继承的友方玩家 UUID */
    private final Set<UUID> friendlyPlayers = new HashSet<>();

    public LowerVampireEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    /** 属性：30 血 / 4 攻击伤害 / 0.52 移速 / 攻速 1.0 / 追踪 45 / 护甲 4 */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 30.0D)
            .add(Attributes.ATTACK_DAMAGE, 4.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.52D)
            .add(Attributes.ATTACK_SPEED, 1.0D)
            .add(Attributes.FOLLOW_RANGE, 45.0D)
            .add(Attributes.ARMOR, 4.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // 近战攻击：速度 1.0，左右手交替挥击（非僵尸式常驻抬手）
        this.goalSelector.addGoal(1, new VampireAttackGoal(this, 1.0D, false));
        // 平时缓慢游荡
        this.goalSelector.addGoal(2, new RandomStrollGoal(this, 0.8D));
        // 最高仇恨：狼人（优先级 0，范围内有狼人时其他目标选择器全部让位）
        this.targetSelector.addGoal(0, new NearestAttackableTargetGoal<>(this, WerewolfEntity.class, 10, false, false, null));
        // 目标：玩家、村民、铁傀儡（会反击的村民守卫）
        // 用 SilverAwareTargetGoal：穿齐银甲的目标追踪范围从 45 削减到 10
        this.targetSelector.addGoal(1, new SilverAwareTargetGoal<>(this, Player.class, true, true));
        this.targetSelector.addGoal(2, new SilverAwareTargetGoal<>(this, Villager.class, true, true));
        this.targetSelector.addGoal(3, new SilverAwareTargetGoal<>(this, IronGolem.class, true, true));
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

    /**
     * 攻击命中后吸血：目标为玩家或村民时，回复自身 0.25 点生命值。
     * 若自身带有「抑制吸血」效果，则吸血停止。
     */
    @Override
    public boolean doHurtTarget(net.minecraft.server.level.ServerLevel level, Entity target) {
        if (this.isBoundPlayer(target)) return false;
        boolean dealt = super.doHurtTarget(level, target);
        if (dealt && (target instanceof Player || target instanceof Villager)) {
            if (!this.hasEffect(VampireEffects.SUPPRESS_LIFESTEAL.getHolder().orElseThrow())) {
                this.heal(0.25F);
            }
        }
        return dealt;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.ZOMBIE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ZOMBIE_DEATH;
    }

    @Override
    protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        this.playSound(SoundEvents.ZOMBIE_STEP, 0.15F, 1.0F);
    }
}
