package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * 血色地刺：高级吸血鬼第四式，复刻唤魔者尖牙 {@link net.minecraft.world.entity.projectile.EvokerFangs}
 * 的预警→破土→伤害机制，贴图改为红色滴水石锥 {@code blood_spike.png}，伤害 6 点。
 * 独立实体类型，避免改动原版唤魔者地刺。
 */
public class BloodSpikeEntity extends Entity implements TraceableEntity {

    public static final int DEFAULT_WARMUP_DELAY = 20;
    public static final int ATTACK_TRIGGER_TICKS = 14;
    private static final int ATTACK_ANIMATION_TICKS = 22;
    private static final float DAMAGE = 6.0F;

    private int warmup = 0;
    private boolean sentSpikeEvent;
    private int attackAnimation = ATTACK_ANIMATION_TICKS;
    private boolean clientSideAttackStarted;
    private @Nullable EntityReference<LivingEntity> owner;

    public BloodSpikeEntity(EntityType<? extends BloodSpikeEntity> entityType, Level level) {
        super(entityType, level);
    }

    public BloodSpikeEntity(Level level, double x, double y, double z, float yRot, int warmup, @Nullable LivingEntity owner) {
        this(EndReverie.BLOOD_SPIKE.get(), level);
        this.warmup = warmup;
        this.setOwner(owner);
        this.setYRot(yRot * (180.0F / (float) Math.PI));
        this.setPos(x, y, z);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    public void setOwner(@Nullable LivingEntity owner) {
        this.owner = owner == null ? null : EntityReference.of(owner);
    }

    public @Nullable LivingEntity getOwner() {
        return this.owner == null ? null : EntityReference.getLivingEntity(this.owner, this.level());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.warmup = input.getIntOr("Warmup", 0);
        this.owner = EntityReference.read(input, "Owner");
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("Warmup", this.warmup);
        EntityReference.store(this.owner, output, "Owner");
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (this.clientSideAttackStarted) {
                this.attackAnimation--;
                if (this.attackAnimation == ATTACK_TRIGGER_TICKS) {
                    for (int i = 0; i < 12; i++) {
                        double dx = this.getX() + (this.random.nextDouble() * 2.0 - 1.0) * this.getBbWidth() * 0.5;
                        double dy = this.getY() + 0.05 + this.random.nextDouble();
                        double dz = this.getZ() + (this.random.nextDouble() * 2.0 - 1.0) * this.getBbWidth() * 0.5;
                        double vx = (this.random.nextDouble() * 2.0 - 1.0) * 0.3;
                        double vy = 0.3 + this.random.nextDouble() * 0.3;
                        double vz = (this.random.nextDouble() * 2.0 - 1.0) * 0.3;
                        this.level().addParticle(ParticleTypes.CRIT, dx, dy + 1.0, dz, vx, vy, vz);
                    }
                }
            }
        } else if (--this.warmup < 0) {
            if (this.warmup == -8) {
                for (LivingEntity living : this.level().getEntitiesOfClass(
                    LivingEntity.class, this.getBoundingBox().inflate(0.2, 0.0, 0.2))) {
                    this.dealDamageTo(living);
                }
            }
            if (!this.sentSpikeEvent) {
                this.level().broadcastEntityEvent(this, (byte) 4);
                this.sentSpikeEvent = true;
            }
            if (--this.attackAnimation < 0) {
                this.discard();
            }
        }
    }

    private void dealDamageTo(LivingEntity target) {
        LivingEntity owner = this.getOwner();
        if (target.isAlive() && !target.isInvulnerable() && target != owner
            && !(owner instanceof AdvancedVampireEntity vampire && vampire.isBoundPlayer(target))) {
            if (owner == null) {
                target.hurt(this.damageSources().generic(), DAMAGE);
            } else {
                if (owner.isAlliedTo(target)) {
                    return;
                }
                DamageSource source = this.damageSources().mobAttack(owner);
                if (this.level() instanceof ServerLevel serverLevel
                    && target.hurtServer(serverLevel, source, DAMAGE)) {
                    EnchantmentHelper.doPostAttackEffects(serverLevel, target, source);
                }
            }
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        super.handleEntityEvent(id);
        if (id == 4) {
            this.clientSideAttackStarted = true;
            if (!this.isSilent()) {
                this.level().playLocalSound(this.getX(), this.getY(), this.getZ(),
                    SoundEvents.EVOKER_FANGS_ATTACK, this.getSoundSource(), 1.0F,
                    this.random.nextFloat() * 0.2F + 0.85F, false);
            }
        }
    }

    /** 破土动画进度 0→1，供渲染器使用 */
    public float getAttackAnimation(float partialTick) {
        if (!this.clientSideAttackStarted) {
            return 0.0F;
        }
        int i = this.attackAnimation - 2;
        return i <= 0 ? 1.0F : 1.0F - (i - partialTick) / 20.0F;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
