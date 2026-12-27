package io.github.dasylound.end_reverie;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
import io.github.dasylound.end_reverie.WitheredWoodBuilder.ShapeBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 葬枯枝爪的枯木异象实体，以 kind 区分四种形态：
 * 0 = 枯树（5 秒后消散）、1 = 枯手骨（自地下伸出按住目标 3 秒）、
 * 2 = 枯藤（两只手骨交织）、3 = 枯木龙（整条笔直砸下、50 伤并逐节钻入地下约 4 秒）。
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

    private static final int TREE_LIFE = 100;       // 5 秒
    private static final int HAND_LIFE = 60;        // 3 秒
    private static final int VINE_LIFE = 60;
    private static final int DRAGON_HOVER_TICKS = 8;   // 整条龙悬停蓄势
    private static final int DRAGON_DIVE_TICKS = 20;   // 8 蓄势 + 12 笔直俯冲触地
    private static final int DRAGON_BURROW_STEP = 2;   // 每 2 tick 下沉 1 格
    public static final int DRAGON_BURROW_TICKS = 60;  // 下钻 30 格，整条龙没入地下（3 秒）
    private static final int DRAGON_MAX_LIFE = DRAGON_DIVE_TICKS + DRAGON_BURROW_TICKS; // 4 秒

    private int age = 0;
    private int life = TREE_LIFE;
    private @Nullable EntityReference<LivingEntity> owner;
    private @Nullable UUID targetUuid;
    private @Nullable Vec3 targetPos;
    private boolean dragonImpactDone = false;
    private boolean burstSpawned = false;
    private boolean blocksBuilt = false;
    private @Nullable BlockPos blockOrigin;
    private List<ShapeBlock> placedBlocks = List.of();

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
            this.setPos(pos.x, pos.y - 2.0D, pos.z);
        } else if (kind == KIND_DRAGON) {
            this.setPos(pos.x, pos.y + 8.0D, pos.z);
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

        if (!this.burstSpawned) {
            this.burstSpawned = true;
            if (kind == KIND_TREE) {
                this.spawnBurst(72, 0.85D);
                if (this.level() instanceof ServerLevel sl) {
                    playWoodBreakChorus(sl, this.getX(), this.getY(), this.getZ(),
                        6, 0.28F, 0.42F, 2.0D);
                }
            } else if (kind == KIND_HAND) {
                this.spawnBurst(24, 0.35D);
            } else if (kind == KIND_DRAGON && this.level() instanceof ServerLevel sl) {
                // 高空木龙嘎吱作响：一小簇原版木板拆解声
                playWoodBreakChorus(sl, this.getX(), this.getY(), this.getZ(),
                    4, 0.22F, 0.34F, 2.5D);
            }
        }

        if (kind == KIND_HAND) {
            // 自地下 2 格破土伸出：8 tick 完成
            float rise = Math.min(1.0F, this.age / 8.0F);
            this.entityData.set(DATA_PROGRESS, rise);
            if (this.targetPos != null) {
                this.setPos(this.targetPos.x, this.targetPos.y - 2.0D + 2.3D * rise, this.targetPos.z);
            }
            if (this.age % 3 == 0) this.spawnParticles(6);
            if (this.age >= this.life) this.discard();
        } else if (kind == KIND_VINE) {
            this.entityData.set(DATA_PROGRESS, Math.min(1.0F, this.age / 12.0F));
            if (this.age % 2 == 0) this.spawnParticles(5);
            if (this.age >= this.life) this.discard();
        } else if (kind == KIND_DRAGON) {
            LivingEntity target = this.resolveTarget();
            Vec3 dest = target != null ? target.position() : this.targetPos;
            if (dest != null) {
                this.targetPos = dest;
                double y;
                float p;
                if (this.age <= DRAGON_HOVER_TICKS) {
                    // 整条龙笔直立在目标头顶，微微起伏蓄势
                    p = 0.0F;
                    y = dest.y + 8.0D + Math.sin(this.age * 0.6D) * 0.5D;
                } else if (this.age <= DRAGON_DIVE_TICKS) {
                    // 笔直俯冲：龙头从 dest.y+8 加速砸到 dest.y
                    p = (this.age - DRAGON_HOVER_TICKS)
                        / (float) (DRAGON_DIVE_TICKS - DRAGON_HOVER_TICKS);
                    y = dest.y + 8.0D * (1.0D - p * p);
                } else {
                    // 钻地：每 2 tick 下沉 1 格，龙头先入土、龙身逐节跟进
                    p = 1.0F;
                    int steps = (this.age - DRAGON_DIVE_TICKS) / DRAGON_BURROW_STEP;
                    y = dest.y - Math.min(steps, DRAGON_BURROW_TICKS / DRAGON_BURROW_STEP);
                }
                this.entityData.set(DATA_PROGRESS, p);
                this.setPos(dest.x, y, dest.z);
            }
            // 方块形体每 2 tick 精确重定位：地面以下只放空气，露出部分逐节沉入地下
            if (this.level() instanceof ServerLevel sl) {
                BlockPos origin = BlockPos.containing(this.getX(), this.getY(), this.getZ());
                if (!this.blocksBuilt || this.age % DRAGON_BURROW_STEP == 0) {
                    this.rebuildBlocks(sl, origin);
                    if (this.age == 1) {
                        EndReverie.logInfo("[WitheredClaw] wood dragon blocks=" + this.placedBlocks.size());
                    }
                }
            }
            if (this.age < DRAGON_HOVER_TICKS) {
                if (this.age % 3 == 0) this.spawnParticles(8);
            } else if (this.age < DRAGON_DIVE_TICKS) {
                if (this.age % 2 == 0) this.spawnParticles(10);
            } else if (dest != null && this.age % 3 == 0) {
                // 地面木屑：龙身逐节钻入土里时从地面翻出，不挡视野
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CRIT,
                        dest.x, dest.y + 0.5D, dest.z, 8,
                        2.2D, 1.2D, 2.2D, 0.03D);
                }
            }
            // 触地瞬间：50 伤 + 震动 + 密集木板拆解声 + 敌人禁锢
            if (!this.dragonImpactDone && this.age >= DRAGON_DIVE_TICKS) {
                this.dragonImpactDone = true;
                if (!this.level().isClientSide()) {
                    WitheredClawEvents.onDragonImpact(this);
                }
            }
            // 钻地途中：零星木板拆解声，表现木头一节节往土里钻
            if (this.age > DRAGON_DIVE_TICKS && this.age % 6 == 0
                && this.level() instanceof ServerLevel sl) {
                playWoodBreakChorus(sl, this.getX(), this.getY() + 1.0D, this.getZ(),
                    3, 0.20F, 0.32F, 3.0D);
            }
            if (this.age >= DRAGON_MAX_LIFE) {
                this.discard();
            }
        } else {
            // 巨型金合欢原木树：真实方块直接生成，持续 5 秒后连根清除
            if (this.level() instanceof ServerLevel sl && !this.blocksBuilt) {
                this.rebuildBlocks(sl, BlockPos.containing(this.getX(), this.getY(), this.getZ()));
                EndReverie.logInfo("[WitheredClaw] acacia tree blocks=" + this.placedBlocks.size());
            }
            this.entityData.set(DATA_PROGRESS, Math.min(1.0F, this.age / 8.0F));
            if (this.age % 4 == 0) this.spawnParticles(10);
            if (this.age >= this.life - 12 && this.age % 2 == 0) this.spawnParticles(18);
            if (this.age >= this.life) this.discard();
        }
    }

    /** 以真实方块重建当前形体：先精确回收上一帧，再放置新一帧。 */
    private void rebuildBlocks(ServerLevel level, BlockPos origin) {
        if (this.blockOrigin != null && !this.placedBlocks.isEmpty()) {
            WitheredWoodBuilder.clear(level, this.blockOrigin, this.placedBlocks);
        }
        this.placedBlocks = WitheredWoodBuilder.place(level, origin, WitheredWoodBuilder.shape(this.getKind()));
        this.blockOrigin = origin;
        this.blocksBuilt = true;
    }

    private void removeBlocks() {
        if (this.blockOrigin != null && !this.placedBlocks.isEmpty()
            && this.level() instanceof ServerLevel sl) {
            WitheredWoodBuilder.clear(sl, this.blockOrigin, this.placedBlocks);
        }
        this.blockOrigin = null;
        this.placedBlocks = List.of();
        this.blocksBuilt = false;
    }

    @Override
    public void remove(RemovalReason reason) {
        this.removeBlocks();
        super.remove(reason);
    }

    private @Nullable LivingEntity resolveTarget() {
        if (this.targetUuid == null) return null;
        if (this.level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(this.targetUuid);
            return e instanceof LivingEntity le && le.isAlive() ? le : null;
        }
        return null;
    }

    /** 破土/出现的爆发粒子：黑墨、木屑、暗红孢子齐飞。 */
    private void spawnBurst(int count, double speed) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        double y = this.getY() + 0.6D;
        for (int i = 0; i < count; i++) {
            var type = i % 3 == 0 ? ParticleTypes.CRIMSON_SPORE
                : (i % 3 == 1 ? ParticleTypes.SQUID_INK : ParticleTypes.CRIT);
            double ang = sl.getRandom().nextDouble() * Math.PI * 2.0D;
            double r = sl.getRandom().nextDouble() * speed;
            sl.sendParticles(type,
                this.getX() + (sl.getRandom().nextDouble() - 0.5D) * 1.8D,
                y + (sl.getRandom().nextDouble() - 0.5D) * 1.0D,
                this.getZ() + (sl.getRandom().nextDouble() - 0.5D) * 1.8D,
                1, Math.cos(ang) * r, 0.12D + sl.getRandom().nextDouble() * speed,
                Math.sin(ang) * r, 0.03D);
        }
    }

    /** 持续存在的枯木气息粒子。 */
    private void spawnParticles(int count) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        double y = this.getKind() == KIND_DRAGON ? this.getY() : this.getY() + 1.2D;
        for (int i = 0; i < count; i++) {
            sl.sendParticles(i % 3 == 0 ? ParticleTypes.CRIMSON_SPORE : ParticleTypes.SQUID_INK,
                this.getX() + (sl.getRandom().nextDouble() - 0.5D) * 2.4D,
                y + (sl.getRandom().nextDouble() - 0.5D) * 2.2D,
                this.getZ() + (sl.getRandom().nextDouble() - 0.5D) * 2.4D,
                1, 0.06D, 0.16D, 0.06D, 0.02D);
        }
    }

    /**
     * 密集叠加原版木板拆解声：模拟一大堆木板在同一瞬间被拆掉。
     * 每次独立随机音高与落点，避免单声放大造成的塑料感；走 BLOCKS 声道贴合方块破坏。
     */
    private static void playWoodBreakChorus(ServerLevel level, double x, double y, double z,
                                            int count, float volMin, float volMax, double spread) {
        for (int i = 0; i < count; i++) {
            var rand = level.getRandom();
            double dx = (rand.nextDouble() - 0.5D) * spread;
            double dy = rand.nextDouble() * Math.max(1.0D, spread * 0.6D);
            double dz = (rand.nextDouble() - 0.5D) * spread;
            float vol = volMin + rand.nextFloat() * (volMax - volMin);
            float pitch = 0.85F + rand.nextFloat() * 0.40F;
            level.playSound(null, x + dx, y + dy, z + dz,
                SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, vol, pitch);
        }
    }

    /** 枯木龙吟砸地：一大片原版木板同时拆解的脆响 + 清爽木屑灵光粒子 + 地面冲击环。 */
    public void playDragonImpactEffects() {
        if (this.level() instanceof ServerLevel sl) {
            // 整条木龙同时崩成几十块木板：只用原版 block.wood.break 密集叠加，不加铁砧/爆炸/风压
            playWoodBreakChorus(sl, this.getX(), this.getY(), this.getZ(),
                28, 0.30F, 0.50F, 6.0D);
            // 环形冲击波：贴地横向炸开，颗粒细小不遮视线
            for (int i = 0; i < 96; i++) {
                double a = (i / 96.0D) * Math.PI * 2.0D;
                double r = 2.5D + sl.getRandom().nextDouble() * 2.5D;
                sl.sendParticles(ParticleTypes.CRIT,
                    this.getX() + Math.cos(a) * r, this.getY() + 0.4D,
                    this.getZ() + Math.sin(a) * r, 1,
                    Math.cos(a) * 6.5D, 0.8D, Math.sin(a) * 6.5D, 0.02D);
            }
            // 木屑飞溅与枯木灵光：稀疏、明亮、不糊屏
            sl.sendParticles(ParticleTypes.SQUID_INK,
                this.getX(), this.getY() + 1.0D, this.getZ(), 48,
                4.5D, 2.6D, 4.5D, 0.04D);
            sl.sendParticles(ParticleTypes.CRIMSON_SPORE,
                this.getX(), this.getY() + 2.0D, this.getZ(), 36,
                3.5D, 1.6D, 3.5D, 0.03D);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
