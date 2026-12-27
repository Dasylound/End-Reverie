package io.github.dasylound.end_reverie;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 葬枯枝爪的枯木异象实体，以 kind 区分四种形态：
 * 0 = 枯树（5 秒后消散）、1 = 枯手骨（自地下伸出按住目标 3 秒）、
 * 2 = 枯藤（两只手骨交织）、3 = 枯木龙（自敌人头顶俯冲降下，50 点伤害）。
 */
public class WitheredEffectEntity extends Entity implements TraceableEntity {

    public static final byte KIND_TREE = 0;
    public static final byte KIND_HAND = 1;
    public static final byte KIND_VINE = 2;
    public static final byte KIND_DRAGON = 3;

    private static final EntityDataAccessor<Byte> DATA_KIND =
        SynchedEntityData.defineId(WitheredEffectEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_PROGRESS =
        SynchedEntityData.defineId(WitheredEffectEntity.class, EntityDataSerializers.FLOAT);

    private static final int TREE_LIFE = 100;      // 5 秒
    private static final int HAND_LIFE = 60;       // 3 秒
    private static final int VINE_LIFE = 60;       // 与禁锢同步
    private static final int DRAGON_DIVE_TICKS = 12;
    private static final int DRAGON_MAX_LIFE = 40;

    private int age = 0;
    private int life = TREE_LIFE;
    private @Nullable EntityReference<LivingEntity> owner;
    private @Nullable UUID targetUuid;
    private @Nullable Vec3 targetPos;
    private boolean dragonImpactDone = false;

    public WitheredEffectEntity(EntityType<? extends WitheredEffectEntity> type, Level level) {
        super(type, level);
    }

    public WitheredEffectEntity(Level level, byte kind, Vec3 pos,
                               @Nullable LivingEntity owner, @Nullable LivingEntity target) {
        this(EndReverie.WITHERED_EFFECT.get(), level);
        this.entityData.set(DATA_KIND, kind);
        this.entityData.set(DATA_PROGRESS, 0.0F);
        this.owner = owner == null ? null : EntityReference.of(owner);
        this.targetUuid = target == null ? null : target.getUUID();
        this.targetPos = target == null ? pos : target.position();
        this.life = switch (kind) {
            case KIND_HAND -> HAND_LIFE;
            case KIND_VINE -> VINE_LIFE;
            case KIND_DRAGON -> DRAGON_MAX_LIFE;
            default -> TREE_LIFE;
        };
        if (kind == KIND_HAND) {
            this.setPos(pos.x, pos.y - 1.6D, pos.z);
        } else if (kind == KIND_DRAGON) {
            this.setPos(pos.x, pos.y + 10.0D, pos.z);
        } else {
            this.setPos(pos);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_KIND, KIND_TREE);
        builder.define(DATA_PROGRESS, 0.0F);
    }

    public byte getKind() {
        return this.entityData.get(DATA_KIND);
    }

    public float getProgress() {
        return this.entityData.get(DATA_PROGRESS);
    }

    public void setOwner(@Nullable LivingEntity owner) {
        this.owner = owner == null ? null : EntityReference.of(owner);
    }

    public @Nullable LivingEntity getOwner() {
        return this.owner == null ? null : EntityReference.getLivingEntity(this.owner, this.level());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.entityData.set(DATA_KIND, input.getByteOr("Kind", KIND_TREE));
        this.age = input.getIntOr("Age", 0);
        this.life = input.getIntOr("Life", TREE_LIFE);
        this.owner = EntityReference.read(input, "Owner");
        this.targetUuid = input.getString("Target").map(UUID::fromString).orElse(null);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putByte("Kind", this.getKind());
        output.putInt("Age", this.age);
        output.putInt("Life", this.life);
        EntityReference.store(this.owner, output, "Owner");
        if (this.targetUuid != null) output.putString("Target", this.targetUuid.toString());
    }

    @Override
    public void tick() {
        super.tick();
        byte kind = this.getKind();
        this.age++;

        if (kind == KIND_HAND) {
            // 自地下伸出：6 tick 完成破土上升
            float rise = Math.min(1.0F, this.age / 6.0F);
            this.entityData.set(DATA_PROGRESS, rise);
            if (this.targetPos != null) {
                this.setPos(this.targetPos.x, this.targetPos.y - 1.6D + 1.9D * rise, this.targetPos.z);
            }
            if (this.age % 4 == 0) this.spawnParticles(3);
            if (this.age >= this.life) this.discard();
        } else if (kind == KIND_VINE) {
            this.entityData.set(DATA_PROGRESS, Math.min(1.0F, this.age / 12.0F));
            if (this.age % 3 == 0) this.spawnParticles(2);
            if (this.age >= this.life) this.discard();
        } else if (kind == KIND_DRAGON) {
            LivingEntity target = this.resolveTarget();
            Vec3 dest = target != null ? target.position() : this.targetPos;
            if (dest != null) {
                this.targetPos = dest;
                float p = Math.min(1.0F, this.age / (float) DRAGON_DIVE_TICKS);
                this.entityData.set(DATA_PROGRESS, p);
                double startY = dest.y + 10.0D;
                double y = startY + (dest.y + 0.4D - startY) * p;
                this.setPos(dest.x, y, dest.z);
            }
            if (this.age % 2 == 0) this.spawnParticles(5);
            if (!this.dragonImpactDone && (this.age >= DRAGON_DIVE_TICKS || this.age >= this.life)) {
                this.dragonImpactDone = true;
                if (!this.level().isClientSide()) {
                    WitheredClawEvents.onDragonImpact(this);
                }
                this.discard();
            }
        } else {
            // 枯树：生长动画 + 持续 5 秒
            this.entityData.set(DATA_PROGRESS, Math.min(1.0F, this.age / 8.0F));
            if (this.age % 6 == 0) this.spawnParticles(3);
            if (this.age >= this.life) this.discard();
        }
    }

    private @Nullable LivingEntity resolveTarget() {
        if (this.targetUuid == null) return null;
        if (this.level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(this.targetUuid);
            return e instanceof LivingEntity le && le.isAlive() ? le : null;
        }
        return null;
    }

    private void spawnParticles(int count) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        double y = this.getKind() == KIND_DRAGON ? this.getY() : this.getY() + 0.8D;
        for (int i = 0; i < count; i++) {
            sl.sendParticles(i % 3 == 0 ? ParticleTypes.CRIMSON_SPORE : ParticleTypes.SQUID_INK,
                this.getX() + (sl.getRandom().nextDouble() - 0.5D) * 1.6D,
                y + (sl.getRandom().nextDouble() - 0.5D) * 1.4D,
                this.getZ() + (sl.getRandom().nextDouble() - 0.5D) * 1.6D,
                1, 0.06D, 0.12D, 0.06D, 0.02D);
        }
    }

    /** 枯木龙吟降下时的音效与爆裂木屑。 */
    public void playDragonImpactEffects() {
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.4F, 0.55F);
            sl.sendParticles(ParticleTypes.CRIMSON_SPORE,
                this.getX(), this.getY(), this.getZ(), 36,
                1.8D, 1.2D, 1.8D, 0.25D);
            sl.sendParticles(ParticleTypes.CRIT,
                this.getX(), this.getY(), this.getZ(), 24,
                1.6D, 1.0D, 1.6D, 0.28D);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
