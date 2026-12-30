package io.github.dasylound.end_reverie;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 多姆卡利虫：潜伏型地下掠食者。
 *
 * <p>数值：生命 200、攻击 12、速度 0.6、护甲 3、击退抗性 0.8、追踪范围 80，敌对生物。
 *
 * <p>攻击方式：
 * <ol>
 *   <li><b>钻地突袭（远距离）</b>：钻入地下，从猎物身旁破土而出并撕咬（12 伤害）。</li>
 *   <li><b>口器钳制（近距离）</b>：张嘴用口器旁的大钳夹住猎物使其无法移动，注入毒素（反胃 10 秒）
 *       并撕咬（12 伤害）。</li>
 * </ol>
 *
 * <p>驯服：可喂食托帕石 / 石榴石 / 黑碧玺 / 月光石驯服，每只随机需要 3~5 块（首块喂食时确定）。
 * 驯服后立刻缩回地下（实体收进 {@link DomkaliWormSavedData}），用 {@link DomkaliStaffItem}
 * 可以把它从身边召唤出土。被召唤出来后跟随主人、只攻击主人的敌人；已驯服的虫可继续喂食宝石回血
 * （每块 50 点），离主人超过 24 格会主动钻地再从主人身边钻出；主人离线 / 死亡 / 跨维度 /
 * 潜行右键法杖时重新退回地下。
 */
public class DomkaliWormEntity extends Monster {

    // ==================== 同步状态 ====================
    private static final EntityDataAccessor<Integer> DATA_STATE =
        SynchedEntityData.defineId(DomkaliWormEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_TICKS =
        SynchedEntityData.defineId(DomkaliWormEntity.class, EntityDataSerializers.INT);
    /** 表皮变种：0 = 普通橙棕，1 = 沼泽绿色版 */
    private static final EntityDataAccessor<Integer> DATA_VARIANT =
        SynchedEntityData.defineId(DomkaliWormEntity.class, EntityDataSerializers.INT);

    public static final int VARIANT_NORMAL = 0;
    public static final int VARIANT_SWAMP = 1;

    /** 地表常态：行走 / 追击 / 索敌 */
    public static final int STATE_IDLE = 0;
    /** 钻地攻击的前摇：原地沉入地下 */
    public static final int STATE_BURROW_DIG = 1;
    /** 地下潜行接近猎物（完全不可见、免疫伤害） */
    public static final int STATE_UNDERGROUND = 2;
    /** 破土而出（破土过程中对附近猎物结算撕咬） */
    public static final int STATE_EMERGING = 3;
    /** 近距离口器钳制 */
    public static final int STATE_GRAB = 4;
    /** 被驯服后沉入地下 */
    public static final int STATE_TAME_BURY = 5;

    // ==================== 数值参数 ====================
    private static final double FOLLOW_RANGE = 80.0D;
    /** 触发口器钳制的距离 */
    private static final double GRAB_START_RANGE = 4.5D;
    /** 触发钻地突袭的最小距离（更近就直接钳制或走近） */
    private static final double BURROW_START_RANGE = 8.0D;
    private static final int BURROW_DIG_TICKS = 12;
    private static final int UNDERGROUND_TIMEOUT = 140;
    private static final double UNDERGROUND_SPEED = 1.1D;
    /** 地下潜行时离猎物水平距离多少格以内就破土 */
    private static final double EMERGE_HORIZONTAL_RANGE = 2.8D;
    private static final int EMERGE_TICKS = 10;
    private static final int EMERGE_BITE_TICK = 5;
    private static final double EMERGE_BITE_RANGE = 5.0D;
    private static final int GRAB_TICKS = 40;
    private static final int GRAB_TOXIN_TICK = 16;
    private static final int GRAB_BITE_TICK = 28;
    /** 反胃（毒素）持续时间：10 秒 */
    private static final int NAUSEA_DURATION = 200;
    private static final int TAME_BURY_TICKS = 16;
    /** 驯服后离主人超过该距离：主动钻入地底，再从主人身边钻出（而不是被收回存档） */
    private static final double OWNER_RELOCATE_DISTANCE = 24.0D;
    private static final double OWNER_RELOCATE_SPEED = 1.8D;
    private static final double TAMED_FOLLOW_START = 6.0D;
    /** 已驯服的虫每吃一块宝石恢复的生命值 */
    private static final float GEM_HEAL_AMOUNT = 50.0F;

    // ==================== 实例状态（服务端） ====================
    private UUID ownerUuid;
    private boolean tamed;
    /** 驯服后离主人过远时，正在执行「钻地 → 到主人身边破土」的转移 */
    private boolean relocatingToOwner;
    private int tameCost;
    private int tameProgress;
    private int burrowCooldown;
    private int grabCooldown;
    private int targetScanCooldown;
    private int actionTicks;
    private int undergroundTicks;
    private LivingEntity grabTarget;
    private double grabAnchorY;
    private int lastSyncedActionTick = -1;

    public DomkaliWormEntity(EntityType<? extends DomkaliWormEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 200.0D)
            .add(Attributes.ATTACK_DAMAGE, 12.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.6D)
            .add(Attributes.ARMOR, 3.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D)
            .add(Attributes.ATTACK_SPEED, 0.5D)
            .add(Attributes.FOLLOW_RANGE, 80.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_IDLE);
        builder.define(DATA_ACTION_TICKS, 0);
        builder.define(DATA_VARIANT, VARIANT_NORMAL);
    }

    @Override
    protected void registerGoals() {
        // 移动 / 索敌 / 两种攻击都在 customServerAiStep 的状态机里控制，避免原版目标与移动 Goal 干扰
        this.goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WARDEN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WARDEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WARDEN_DEATH;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return !this.tamed;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return this.tamed || super.requiresCustomPersistence();
    }

    // ==================== 状态读写 ====================

    public int getWormState() {
        return this.entityData.get(DATA_STATE);
    }

    public int getActionTicks() {
        return this.entityData.get(DATA_ACTION_TICKS);
    }

    /** 表皮变种：0=普通，1=沼泽绿色版 */
    public int getVariant() {
        return this.entityData.get(DATA_VARIANT);
    }

    public boolean isSwampVariant() {
        return this.getVariant() == VARIANT_SWAMP;
    }

    public void setSwampVariant(boolean swamp) {
        this.entityData.set(DATA_VARIANT, swamp ? VARIANT_SWAMP : VARIANT_NORMAL);
    }

    /** 沼泽 / 红树林沼泽会生成绿色表皮版，其余（恶地、沙漠）为普通版 */
    private static boolean isSwampBiome(ServerLevelAccessor level, BlockPos pos) {
        return level.getBiome(pos).is(Biomes.SWAMP) || level.getBiome(pos).is(Biomes.MANGROVE_SWAMP);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData);
        this.setSwampVariant(isSwampBiome(level, this.blockPosition()));
        return data;
    }

    private void setWormState(int state) {
        this.entityData.set(DATA_STATE, state);
        this.actionTicks = 0;
        this.lastSyncedActionTick = -1;
        this.entityData.set(DATA_ACTION_TICKS, 0);
    }

    public boolean isTamedWorm() {
        return this.tamed;
    }

    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public void setTamedByOwner(UUID owner) {
        this.ownerUuid = owner;
        this.tamed = owner != null;
        if (this.tamed) {
            this.setPersistenceRequired();
        }
    }

    private void syncActionTicks() {
        if (this.actionTicks != this.lastSyncedActionTick) {
            this.lastSyncedActionTick = this.actionTicks;
            this.entityData.set(DATA_ACTION_TICKS, this.actionTicks);
        }
    }

    /** 完全藏在地下 / 正在沉入地下的阶段：不可选中、免疫一切伤害 */
    private boolean isHiddenState() {
        int state = this.getWormState();
        return state == STATE_BURROW_DIG || state == STATE_UNDERGROUND || state == STATE_TAME_BURY;
    }

    @Override
    public boolean isPickable() {
        return super.isPickable() && !this.isHiddenState();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isHiddenState()) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    // ==================== 存档 ====================

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (this.ownerUuid != null) {
            output.putString("Owner", this.ownerUuid.toString());
        }
        output.putBoolean("Tamed", this.tamed);
        output.putInt("TameCost", this.tameCost);
        output.putInt("TameProgress", this.tameProgress);
        output.putInt("Variant", this.getVariant());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.ownerUuid = input.getString("Owner").map(s -> {
            try {
                return UUID.fromString(s);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }).orElse(null);
        this.tamed = input.getBooleanOr("Tamed", false) && this.ownerUuid != null;
        this.tameCost = input.getIntOr("TameCost", 0);
        this.tameProgress = input.getIntOr("TameProgress", 0);
        this.entityData.set(DATA_VARIANT, input.getIntOr("Variant", VARIANT_NORMAL) == VARIANT_SWAMP
            ? VARIANT_SWAMP : VARIANT_NORMAL);
        if (this.tamed) {
            this.setPersistenceRequired();
        }
        // 读档时清理一切临时状态，避免实体永久卡在地下或在读档后处于异常动作中
        this.relocatingToOwner = false;
        this.grabTarget = null;
        this.setWormState(STATE_IDLE);
        this.setInvisible(false);
        this.noPhysics = false;
        this.setNoGravity(false);
    }

    // ==================== 驯服交互 ====================

    private static boolean isTameGem(ItemStack stack) {
        return stack.is(EndReverie.TOPAZ.get()) || stack.is(EndReverie.GARNET.get())
            || stack.is(EndReverie.BLACK_TOURMALINE.get()) || stack.is(EndReverie.MOONSTONE.get());
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!isTameGem(stack)) {
            return super.mobInteract(player, hand);
        }
        if (this.getWormState() != STATE_IDLE) {
            return InteractionResult.PASS;
        }
        // 已驯服：喂食任意宝石回血（每块恢复 50 点生命值）
        if (this.tamed) {
            if (this.getHealth() >= this.getMaxHealth()) {
                return InteractionResult.PASS;
            }
            if (this.level() instanceof ServerLevel level) {
                stack.consume(1, player);
                this.heal(GEM_HEAL_AMOUNT);
                level.playSound(null, this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                    SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.8F, 0.9F + this.getRandom().nextFloat() * 0.2F);
                level.sendParticles(ParticleTypes.HEART,
                    this.getX(), this.getY() + this.getBbHeight() * 0.7D, this.getZ(),
                    10, 0.4D, 0.4D, 0.4D, 0.02D);
                player.displayClientMessage(Component.translatable(
                    "message.end_reverie.domkali_worm.healed", (int) GEM_HEAL_AMOUNT), true);
            }
            return InteractionResult.SUCCESS;
        }
        // 未驯服：喂食宝石驯服
        if (this.level() instanceof ServerLevel level) {
            if (this.tameCost <= 0) {
                // 每只多姆卡利虫首次喂食时确定所需宝石数：3~5 块
                this.tameCost = 3 + this.getRandom().nextInt(3);
            }
            stack.consume(1, player);
            this.tameProgress++;
            level.playSound(null, this.getX(), this.getY() + this.getBbHeight() * 0.5D, this.getZ(),
                SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.8F, 0.9F + this.getRandom().nextFloat() * 0.2F);
            if (this.tameProgress >= this.tameCost) {
                this.tameBy(player, level);
            } else {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    this.getX(), this.getY() + this.getBbHeight() * 0.6D, this.getZ(),
                    8, 0.35D, 0.35D, 0.35D, 0.02D);
                player.displayClientMessage(Component.translatable(
                    "message.end_reverie.domkali_worm.tame_progress", this.tameProgress, this.tameCost), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private void tameBy(Player player, ServerLevel level) {
        this.ownerUuid = player.getUUID();
        this.tamed = true;
        this.relocatingToOwner = false;
        this.setTarget(null);
        this.grabTarget = null;
        this.getNavigation().stop();
        this.setPersistenceRequired();
        this.setWormState(STATE_TAME_BURY);
        level.sendParticles(ParticleTypes.HEART,
            this.getX(), this.getY() + this.getBbHeight() * 0.7D, this.getZ(),
            12, 0.4D, 0.4D, 0.4D, 0.02D);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.WARDEN_AMBIENT, SoundSource.NEUTRAL, 0.8F, 1.4F);
        player.displayClientMessage(Component.translatable("message.end_reverie.domkali_worm.tamed"), false);
    }

    // ==================== 主 AI 状态机 ====================

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.burrowCooldown > 0) this.burrowCooldown--;
        if (this.grabCooldown > 0) this.grabCooldown--;
        if (this.targetScanCooldown > 0) this.targetScanCooldown--;

        switch (this.getWormState()) {
            case STATE_IDLE -> this.tickIdle(level);
            case STATE_BURROW_DIG -> this.tickBurrowDig(level);
            case STATE_UNDERGROUND -> this.tickUnderground(level);
            case STATE_EMERGING -> this.tickEmerging(level);
            case STATE_GRAB -> this.tickGrab(level);
            case STATE_TAME_BURY -> this.tickTameBury(level);
            default -> this.setWormState(STATE_IDLE);
        }
        this.syncActionTicks();
    }

    private void tickIdle(ServerLevel level) {
        if (this.targetScanCooldown <= 0) {
            this.targetScanCooldown = 10;
            this.updateTarget(level);
        }
        LivingEntity target = this.getTarget();
        if (target != null && (!target.isAlive() || target.isRemoved())) {
            this.setTarget(null);
            target = null;
        }

        if (this.tamed) {
            ServerPlayer owner = this.resolveOwner(level);
            if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != level) {
                // 主人不在场：重新退回地下，之后可随时用法杖再召唤
                this.retreatUnderground(level);
                return;
            }
            if (owner.distanceToSqr(this) > OWNER_RELOCATE_DISTANCE * OWNER_RELOCATE_DISTANCE) {
                // 离主人过远：主动钻地，再从主人身边破土而出
                this.startOwnerRelocate(level);
                return;
            }
            if (target == null) {
                if (owner.distanceToSqr(this) > TAMED_FOLLOW_START * TAMED_FOLLOW_START) {
                    if (this.tickCount % 10 == 0) {
                        this.getNavigation().moveTo(owner, 1.0D);
                    }
                } else {
                    this.getNavigation().stop();
                }
                this.getLookControl().setLookAt(owner, 10.0F, 10.0F);
                return;
            }
        }

        if (target == null) {
            if (this.tickCount % 80 == 0 && this.getNavigation().isDone()) {
                this.wander();
            }
            return;
        }

        double dist = this.distanceTo(target);
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);

        // 近距离：张口钳制
        if (this.grabCooldown <= 0 && dist <= GRAB_START_RANGE && this.canGrab(target)) {
            this.startGrab(level, target);
            return;
        }
        // 远距离：钻地突袭
        if (this.burrowCooldown <= 0 && dist >= BURROW_START_RANGE && dist <= FOLLOW_RANGE) {
            this.startBurrow(level, target);
            return;
        }
        if (dist > 3.0D && this.tickCount % 10 == 0) {
            this.getNavigation().moveTo(target, 1.0D);
        }
    }

    private void wander() {
        double dx = this.getX() + (this.getRandom().nextDouble() * 2.0D - 1.0D) * 10.0D;
        double dz = this.getZ() + (this.getRandom().nextDouble() * 2.0D - 1.0D) * 10.0D;
        this.getNavigation().moveTo(dx, this.getY(), dz, 0.8D);
    }

    // ==================== 攻击一：钻地突袭 ====================

    private void startOwnerRelocate(ServerLevel level) {
        this.setTarget(null);
        this.grabTarget = null;
        this.relocatingToOwner = true;
        this.setWormState(STATE_BURROW_DIG);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.WARDEN_DIG, SoundSource.NEUTRAL, 0.9F, 1.0F);
        this.spawnDirtParticles(level, this.getX(), this.getY(), this.getZ(), 18);
    }

    private void startBurrow(ServerLevel level, LivingEntity target) {
        this.relocatingToOwner = false;
        this.setTarget(target);
        this.setWormState(STATE_BURROW_DIG);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.burrowCooldown = this.attackCooldownTicks();
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.WARDEN_DIG, SoundSource.HOSTILE, 1.0F, 1.05F);
        this.spawnDirtParticles(level, this.getX(), this.getY(), this.getZ(), 18);
    }

    private void tickBurrowDig(ServerLevel level) {
        this.actionTicks++;
        this.setDeltaMovement(Vec3.ZERO);
        if (this.actionTicks >= BURROW_DIG_TICKS) {
            this.setWormState(STATE_UNDERGROUND);
            this.undergroundTicks = 0;
            this.setInvisible(true);
            this.noPhysics = true;
            this.setNoGravity(true);
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    private void tickUnderground(ServerLevel level) {
        this.undergroundTicks++;
        if (this.tamed && this.relocatingToOwner) {
            ServerPlayer owner = this.resolveOwner(level);
            if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != level) {
                this.relocatingToOwner = false;
                this.retreatUnderground(level);
                return;
            }
            double odx = owner.getX() - this.getX();
            double odz = owner.getZ() - this.getZ();
            double ohoriz = Math.sqrt(odx * odx + odz * odz);
            if (ohoriz <= EMERGE_HORIZONTAL_RANGE) {
                this.relocatingToOwner = false;
                this.emergeNear(level, owner);
                return;
            }
            double speed = Math.max(UNDERGROUND_SPEED, OWNER_RELOCATE_SPEED);
            double step = Math.min(speed, ohoriz);
            double nx = this.getX() + odx / ohoriz * step;
            double nz = this.getZ() + odz / ohoriz * step;
            this.setPos(nx, owner.getY(), nz);
            if (this.tickCount % 2 == 0) {
                this.spawnDirtParticles(level, nx, owner.getY(), nz, 4);
            }
            if (this.tickCount % 12 == 0) {
                level.playSound(null, nx, owner.getY(), nz, SoundEvents.WARDEN_DIG,
                    SoundSource.NEUTRAL, 0.45F, 0.8F + this.getRandom().nextFloat() * 0.2F);
            }
            return;
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || target.isRemoved() || this.undergroundTicks > UNDERGROUND_TIMEOUT) {
            Vec3 spot = findGroundSpot(level, this.getX(), this.getY(), this.getZ(), 0.0D, 1.0D);
            if (spot == null) {
                spot = this.position();
            }
            this.emergeAt(level, spot.x, spot.y, spot.z, this.getYRot());
            return;
        }
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz <= EMERGE_HORIZONTAL_RANGE) {
            this.emergeNear(level, target);
            return;
        }
        double step = Math.min(UNDERGROUND_SPEED, horiz);
        double nx = this.getX() + dx / horiz * step;
        double nz = this.getZ() + dz / horiz * step;
        this.setPos(nx, target.getY(), nz);
        if (this.tickCount % 2 == 0) {
            this.spawnDirtParticles(level, nx, target.getY(), nz, 4);
        }
        if (this.tickCount % 12 == 0) {
            level.playSound(null, nx, target.getY(), nz, SoundEvents.WARDEN_DIG,
                SoundSource.HOSTILE, 0.45F, 0.8F + this.getRandom().nextFloat() * 0.2F);
        }
    }

    private void emergeNear(ServerLevel level, LivingEntity target) {
        Vec3 spot = findGroundSpot(level, target.getX(), target.getY(), target.getZ(), 1.7D, 2.9D);
        if (spot == null) {
            spot = findGroundSpot(level, target.getX(), target.getY(), target.getZ(), 0.4D, 1.5D);
        }
        if (spot == null) {
            spot = target.position();
        }
        float yaw = yawToward(spot.x, spot.z, target.getX(), target.getZ());
        this.emergeAt(level, spot.x, spot.y, spot.z, yaw);
    }

    private void emergeAt(ServerLevel level, double x, double y, double z, float yaw) {
        this.relocatingToOwner = false;
        this.setInvisible(false);
        this.noPhysics = false;
        this.setNoGravity(false);
        this.snapTo(x, y, z, yaw, 0.0F);
        this.setYHeadRot(yaw);
        this.setDeltaMovement(Vec3.ZERO);
        this.resetFallDistance();
        this.setWormState(STATE_EMERGING);
        level.playSound(null, x, y, z, SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.0F, 1.1F);
        this.spawnDirtParticles(level, x, y, z, 24);
    }

    private void tickEmerging(ServerLevel level) {
        this.actionTicks++;
        this.setDeltaMovement(Vec3.ZERO);
        // 钻出地面时破坏身位上的方块（潜入地下途中不破坏方块）
        this.carveEmergeSpace(level);
        if (this.actionTicks == EMERGE_BITE_TICK) {
            LivingEntity target = this.getTarget();
            if (target != null && target.isAlive() && !target.isRemoved()
                    && this.distanceTo(target) <= EMERGE_BITE_RANGE) {
                boolean hurt = target.hurtServer(level, this.damageSources().mobAttack(this), this.attackDamage());
                if (hurt) {
                    level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 1.0F, 1.1F);
                }
            }
        }
        if (this.actionTicks >= EMERGE_TICKS) {
            this.setWormState(STATE_IDLE);
        }
    }

    /**
     * 破土而出时破坏方块：以虫所在的一格为中心，从脚底地面方块向上清理到模型高度
     * （基岩、屏障等不可破坏方块与流体除外）。潜入地下阶段不会调用此方法，因此不破坏方块。
     */
    private void carveEmergeSpace(ServerLevel level) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(this.getX());
        int bz = Mth.floor(this.getZ());
        // 脚底支撑方块（用 -0.05 容差以正确处理台阶/半砖顶部）：从它开始向上清理身位
        int bottom = Mth.floor(this.getY() - 0.05D);
        int top = Mth.floor(this.getY() + this.getBbHeight() - 0.05D);
        for (int by = bottom; by <= top; by++) {
            pos.set(bx, by, bz);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            if (!state.getFluidState().isEmpty()) {
                continue;
            }
            if (state.getDestroySpeed(level, pos) < 0.0F) {
                continue;
            }
            level.destroyBlock(pos, true, this, 512);
        }
    }

    // ==================== 攻击二：口器钳制 ====================

    private boolean canGrab(LivingEntity target) {
        if (target == null || !target.isAlive() || target.isRemoved() || target.isSpectator()) {
            return false;
        }
        if (target instanceof Player p) {
            return !p.isCreative() && !p.isSpectator();
        }
        return true;
    }

    private void startGrab(ServerLevel level, LivingEntity target) {
        this.setWormState(STATE_GRAB);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.grabTarget = target;
        this.grabAnchorY = target.getY();
        this.grabCooldown = this.attackCooldownTicks();
        this.setTarget(target);
        this.getLookControl().setLookAt(target, 60.0F, 60.0F);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.25F);
    }

    private void tickGrab(ServerLevel level) {
        this.actionTicks++;
        LivingEntity target = this.grabTarget;
        if (target == null || !target.isAlive() || target.isRemoved() || target.level() != level || target.isSpectator()) {
            this.endGrab();
            return;
        }
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        if (dx * dx + dz * dz > 64.0D) {
            this.endGrab();
            return;
        }
        // 让大钳始终夹在口器正前方，猎物被按在原地无法移动
        double yawRad = Math.toRadians(this.getYRot());
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double ax = this.getX() + fx * 2.0D;
        double az = this.getZ() + fz * 2.0D;
        target.teleportTo(level, ax, this.grabAnchorY, az, java.util.Set.of(),
            target.getYRot(), target.getXRot(), true);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        target.resetFallDistance();
        this.getLookControl().setLookAt(target, 60.0F, 60.0F);

        if (this.actionTicks == GRAB_TOXIN_TICK) {
            // 注入毒素：反胃 10 秒
            target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, NAUSEA_DURATION, 0), this);
            level.sendParticles(ParticleTypes.ITEM_SLIME,
                target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                16, 0.3D, 0.3D, 0.3D, 0.08D);
            level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EAT.value(), SoundSource.HOSTILE, 1.0F, 0.8F);
        }
        if (this.actionTicks == GRAB_BITE_TICK) {
            boolean hurt = target.hurtServer(level, this.damageSources().mobAttack(this), this.attackDamage());
            if (hurt) {
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 1.0F, 1.0F);
            }
        }
        if (this.actionTicks >= GRAB_TICKS) {
            this.endGrab();
        }
    }

    private void endGrab() {
        this.grabTarget = null;
        if (this.getWormState() == STATE_GRAB) {
            this.setWormState(STATE_IDLE);
        }
    }

    // ==================== 驯服后沉入地下 ====================

    private void tickTameBury(ServerLevel level) {
        this.actionTicks++;
        this.setDeltaMovement(Vec3.ZERO);
        if (this.actionTicks >= TAME_BURY_TICKS) {
            this.retreatUnderground(level);
        }
    }

    /** 法杖召回（潜行右键）：立刻收回地下，无论当前处于什么状态 */
    public void recallToUnderground(ServerLevel level) {
        if (this.isRemoved() || this.getWormState() == STATE_TAME_BURY) {
            return;
        }
        this.retreatUnderground(level);
    }

    /** 收回地下：把当前生命值记入主人名下的地下存档，然后移除实体（可被法杖再次召唤） */
    public void retreatUnderground(ServerLevel level) {
        this.relocatingToOwner = false;
        this.grabTarget = null;
        if (this.ownerUuid != null) {
            DomkaliWormSavedData.get(level).add(this.ownerUuid, this.getHealth(), this.getVariant());
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.WARDEN_DIG, SoundSource.HOSTILE, 1.0F, 0.9F);
        this.spawnDirtParticles(level, this.getX(), this.getY(), this.getZ(), 20);
        this.setInvisible(true);
        this.discard();
    }

    // ==================== 索敌 ====================

    private ServerPlayer resolveOwner(ServerLevel level) {
        return this.ownerUuid == null ? null : level.getServer().getPlayerList().getPlayer(this.ownerUuid);
    }

    private void updateTarget(ServerLevel level) {
        LivingEntity current = this.getTarget();
        if (this.tamed) {
            ServerPlayer owner = this.resolveOwner(level);
            if (owner == null) {
                this.setTarget(null);
                return;
            }
            if (current != null && (!current.isAlive() || !this.isValidOwnerTarget(owner, current))) {
                this.setTarget(null);
                current = null;
            }
            if (current != null) {
                return;
            }
            LivingEntity candidate = null;
            LivingEntity attacker = owner.getLastHurtByMob();
            if (attacker != null && owner.tickCount - owner.getLastHurtByMobTimestamp() < 200
                    && this.isValidOwnerTarget(owner, attacker)) {
                candidate = attacker;
            }
            if (candidate == null) {
                LivingEntity hit = owner.getLastHurtMob();
                if (hit != null && owner.tickCount - owner.getLastHurtMobTimestamp() < 100
                        && this.isValidOwnerTarget(owner, hit)) {
                    candidate = hit;
                }
            }
            if (candidate == null) {
                double best = 16.0D * 16.0D;
                for (Mob mob : level.getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(16.0D),
                        m -> m.getTarget() == owner && this.isValidOwnerTarget(owner, m))) {
                    double d = owner.distanceToSqr(mob);
                    if (d < best) {
                        best = d;
                        candidate = mob;
                    }
                }
            }
            if (candidate != null) {
                this.setTarget(candidate);
            }
        } else {
            if (current != null && (!current.isAlive() || !this.isValidWildTarget(current))) {
                this.setTarget(null);
                current = null;
            }
            if (current != null) {
                return;
            }
            LivingEntity best = null;
            double bestD = FOLLOW_RANGE * FOLLOW_RANGE;
            Player player = level.getNearestPlayer(this, FOLLOW_RANGE);
            if (player != null && this.isValidWildTarget(player)) {
                best = player;
                bestD = this.distanceToSqr(player);
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(32.0D),
                    e -> (e instanceof Villager || e instanceof IronGolem) && this.isValidWildTarget(e))) {
                double d = this.distanceToSqr(e);
                if (d < bestD) {
                    bestD = d;
                    best = e;
                }
            }
            if (best != null) {
                this.setTarget(best);
            }
        }
    }

    private boolean isValidWildTarget(LivingEntity e) {
        if (e == null || e == this || !e.isAlive() || e.isRemoved() || e.isSpectator()) {
            return false;
        }
        if (e instanceof DomkaliWormEntity other && other.tamed) {
            return false;
        }
        if (e instanceof Player p) {
            return !p.isCreative() && !p.isSpectator();
        }
        return e instanceof Villager || e instanceof IronGolem;
    }

    private boolean isValidOwnerTarget(ServerPlayer owner, LivingEntity e) {
        if (e == null || e == owner || e == this || !e.isAlive() || e.isRemoved() || e.isSpectator()) {
            return false;
        }
        if (e instanceof DomkaliWormEntity) {
            return false;
        }
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) {
            return false;
        }
        return this.distanceToSqr(e) <= (FOLLOW_RANGE + 16.0D) * (FOLLOW_RANGE + 16.0D);
    }

    // ==================== 召唤 / 出土支持 ====================

    /** 被法杖召唤：从指定地面位置破土而出（用于新生成或被转移位置的在世个体） */
    public void startSummonedEmerge(ServerLevel level, double x, double y, double z, float yaw, boolean withEffects) {
        this.setInvisible(false);
        this.noPhysics = false;
        this.setNoGravity(false);
        this.snapTo(x, y, z, yaw, 0.0F);
        this.setYHeadRot(yaw);
        this.setDeltaMovement(Vec3.ZERO);
        this.resetFallDistance();
        this.relocatingToOwner = false;
        this.setTarget(null);
        this.grabTarget = null;
        this.setWormState(STATE_EMERGING);
        if (withEffects) {
            level.playSound(null, x, y, z, SoundEvents.WARDEN_EMERGE, SoundSource.NEUTRAL, 1.0F, 1.15F);
            this.spawnDirtParticles(level, x, y, z, 24);
        }
    }

    /** 在中心点周围随机找一个可站立的地面位置（有 2 格空气、下方是实体碰撞方块） */
    public static Vec3 findGroundSpot(ServerLevel level, double cx, double cy, double cz,
                                      double minRadius, double maxRadius) {
        for (int i = 0; i < 24; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double r = minRadius + level.random.nextDouble() * Math.max(0.0D, maxRadius - minRadius);
            double x = cx + Math.cos(angle) * r;
            double z = cz + Math.sin(angle) * r;
            Vec3 spot = groundAt(level, x, cy, z);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    private static Vec3 groundAt(ServerLevel level, double x, double cy, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int topY = Mth.floor(cy) + 3;
        int bottomY = Mth.floor(cy) - 4;
        for (int y = topY; y >= bottomY; y--) {
            pos.set(bx, y, bz);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            BlockPos above1 = new BlockPos(bx, y + 1, bz);
            BlockPos above2 = new BlockPos(bx, y + 2, bz);
            BlockPos above3 = new BlockPos(bx, y + 3, bz);
            BlockPos above4 = new BlockPos(bx, y + 4, bz);
            if (!level.getBlockState(above1).isAir() || !level.getBlockState(above2).isAir()
                    || !level.getBlockState(above3).isAir() || !level.getBlockState(above4).isAir()) {
                continue;
            }
            if (!level.getFluidState(above1).isEmpty() || !level.getFluidState(above2).isEmpty()
                    || !level.getFluidState(above3).isEmpty() || !level.getFluidState(above4).isEmpty()) {
                continue;
            }
            double top = y + shape.max(Direction.Axis.Y);
            return new Vec3(x, top + 0.02D, z);
        }
        return null;
    }

    /** 从 (fromX,fromZ) 朝向 (toX,toZ) 的 Minecraft 偏航角 */
    public static float yawToward(double fromX, double fromZ, double toX, double toZ) {
        return (float) (Mth.atan2(toZ - fromZ, toX - fromX) * (180.0D / Math.PI)) - 90.0F;
    }

    private float attackDamage() {
        return (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    /** 两次攻击之间的间隔（tick）：按 ATTACK_SPEED=0.5 即 40 tick（2 秒一击） */
    private int attackCooldownTicks() {
        double speed = this.getAttributeValue(Attributes.ATTACK_SPEED);
        return speed > 0.0D ? Math.max(10, Mth.floor(20.0D / speed)) : 40;
    }

    private void spawnDirtParticles(ServerLevel level, double x, double y, double z, int count) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()),
            x, y + 0.15D, z, count, 0.6D, 0.15D, 0.6D, 0.15D);
        level.sendParticles(ParticleTypes.POOF, x, y + 0.1D, z,
            Math.max(4, count / 3), 0.5D, 0.1D, 0.5D, 0.03D);
    }
}
