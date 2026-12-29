package io.github.dasylound.end_reverie;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.level.block.Blocks;
import io.github.dasylound.end_reverie.WitheredWoodBuilder.ShapeBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 葬枯枝爪的枯木异象实体，以 kind 区分四种形态：
 * 0 = 枯树（5 秒后消散）、1 = 枯手骨（自地下伸出按住目标 3 秒）、
 * 2 = 枯藤（两只手骨交织）、3 = 枯木龙（整条笔直砸下、50 伤并逐节钻入地下约 2.5 秒）。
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

    /** 原版金合欢原木/木块的方块碎片粒子，即拆掉金合欢木时飞出的带木纹木屑。 */
    private static final BlockParticleOption ACACIA_LOG_CHIPS =
        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ACACIA_LOG.defaultBlockState());
    private static final BlockParticleOption ACACIA_WOOD_CHIPS =
        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ACACIA_WOOD.defaultBlockState());

    private static final int TREE_LIFE = 100;       // 5 秒
    private static final int HAND_LIFE = 60;        // 3 秒
    private static final int VINE_LIFE = 60;
    private static final double DRAGON_DIVE_HEIGHT = 30.0D; // 俯冲起点高度，1 tick 砸落 30 格
    private static final double DRAGON_LENGTH = 72.0D;      // 龙体 -2..70，全长约 72 格
    private static final int DRAGON_HOVER_TICKS = 1;        // 一瞬蓄势
    private static final int DRAGON_DIVE_TICKS = 2;         // 1 蓄势 + 1 tick 极速砸落（30 格/tick）
    public static final int DRAGON_BURROW_TICKS = 48;       // 前段猛钻、后段逐节跟进，整条龙没入地下（2.4 秒）
    private static final int DRAGON_MAX_LIFE = DRAGON_DIVE_TICKS + DRAGON_BURROW_TICKS; // 2.5 秒

    /** 钻地深度曲线：入地前段 4+ 格/tick 高速猛扎，再逐节沉完余下龙身，恰好 48 tick 钻满。 */
    private static double burrowSunk(int age) {
        double t = Math.max(0.0D, Math.min(1.0D,
            (age - DRAGON_DIVE_TICKS) / (double) DRAGON_BURROW_TICKS));
        return Math.min(DRAGON_LENGTH, DRAGON_LENGTH * Math.pow(t, 0.72D));
    }

    private int age = 0;
    private int life = TREE_LIFE;
    private @Nullable EntityReference<LivingEntity> owner;
    private @Nullable UUID targetUuid;
    private @Nullable Vec3 targetPos;
    private boolean dragonImpactDone = false;
    private @Nullable Vec3 impactPos;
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
            this.setPos(pos.x, pos.y + DRAGON_DIVE_HEIGHT, pos.z);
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

    /** 木龙触地时的地面接触点，供持续伤害与禁锢稳定覆盖原地敌人。 */
    public @Nullable Vec3 getImpactPos() {
        return this.impactPos;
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
                        6, 0.90F, 1.20F, 2.0D);
                }
            } else if (kind == KIND_HAND) {
                this.spawnBurst(24, 0.35D);
            } else if (kind == KIND_DRAGON && this.level() instanceof ServerLevel sl) {
                // 高空木龙嘎吱作响：三倍音量的原版木板拆解声
                playWoodBreakChorus(sl, this.getX(), this.getY(), this.getZ(),
                    6, 3.00F, 4.05F, 3.0D);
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
                    // 短促蓄势：整条长龙笔直立于半空
                    p = 0.0F;
                    y = dest.y + DRAGON_DIVE_HEIGHT + Math.sin(this.age * 0.9D) * 0.4D;
                } else if (this.age <= DRAGON_DIVE_TICKS) {
                    // 极速俯冲：1 tick 从 30 格高空一瞬砸落（30 格/tick）
                    p = (this.age - DRAGON_HOVER_TICKS)
                        / (float) (DRAGON_DIVE_TICKS - DRAGON_HOVER_TICKS);
                    y = dest.y + DRAGON_DIVE_HEIGHT * (1.0D - p * p);
                } else {
                    // 钻地：前段猛扎入土、后段逐节沉完 72 格长龙
                    p = 1.0F;
                    y = dest.y - burrowSunk(this.age);
                }
                this.entityData.set(DATA_PROGRESS, p);
                this.setPos(dest.x, y, dest.z);
            }
            // 形体每 tick 精确重定位：地下不放置方块，露出部分逐节沉入土中
            if (this.level() instanceof ServerLevel sl) {
                this.rebuildBlocks(sl, BlockPos.containing(this.getX(), this.getY(), this.getZ()));
                if (this.age == 1) {
                    EndReverie.logInfo("[WitheredClaw] wood dragon blocks=" + this.placedBlocks.size());
                }
            }
            if (this.age < DRAGON_DIVE_TICKS) {
                // 一瞬俯冲：沿整条龙身爆出海量原版金合欢木屑方块粒子
                if (this.level() instanceof ServerLevel sl) {
                    for (int i = 0; i < 120; i++) {
                        sl.sendParticles(i % 2 == 0 ? ACACIA_LOG_CHIPS : ACACIA_WOOD_CHIPS,
                            this.getX() + (sl.getRandom().nextDouble() - 0.5D) * 8.0D,
                            this.getY() + sl.getRandom().nextDouble() * 56.0D,
                            this.getZ() + (sl.getRandom().nextDouble() - 0.5D) * 8.0D,
                            1, 1.6D, 2.6D, 1.6D, 0.06D);
                    }
                    playWoodBreakChorus(sl, this.getX(), this.getY() + 4.0D, this.getZ(),
                        6, 3.00F, 4.20F, 4.5D);
                }
            } else if (dest != null && this.level() instanceof ServerLevel sl) {
                double sunk = burrowSunk(this.age);
                // 地面接触点每 tick 海量原版金合欢木屑翻涌炸开
                sl.sendParticles(ACACIA_LOG_CHIPS,
                    dest.x, dest.y + 0.4D, dest.z, 72,
                    8.5D, 4.5D, 8.5D, 0.06D);
                sl.sendParticles(ACACIA_WOOD_CHIPS,
                    dest.x, dest.y + 0.6D, dest.z, 48,
                    6.0D, 6.5D, 6.0D, 0.07D);
                sl.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    dest.x, dest.y + 0.8D, dest.z, 24,
                    3.5D, 2.0D, 3.5D, 0.03D);
                // 露出地面的整段龙身环绕金合欢木屑，随龙下沉逐节缩短
                if (this.age % 2 == 0 && sunk < 64.0D) {
                    double span = Math.max(2.0D, DRAGON_LENGTH - sunk);
                    for (int i = 0; i < 48; i++) {
                        sl.sendParticles(i % 2 == 0 ? ACACIA_LOG_CHIPS : ACACIA_WOOD_CHIPS,
                            dest.x + (sl.getRandom().nextDouble() - 0.5D) * 8.0D,
                            dest.y + 0.5D + sl.getRandom().nextDouble() * span,
                            dest.z + (sl.getRandom().nextDouble() - 0.5D) * 8.0D,
                            1, 1.2D, 2.0D, 1.2D, 0.06D);
                    }
                }
                // 三倍音量木板拆解声一直响到整条龙完全钻入地下
                if (this.age % 2 == 0 || this.age == DRAGON_MAX_LIFE - 1) {
                    playWoodBreakChorus(sl, dest.x, dest.y + 1.0D, dest.z,
                        6, 3.30F, 4.65F, 5.0D);
                }
            }
            // 触地瞬间：50 伤 + 密集木板合奏 + 敌人禁锢
            if (!this.dragonImpactDone && this.age >= DRAGON_DIVE_TICKS) {
                this.dragonImpactDone = true;
                this.impactPos = this.position();
                if (!this.level().isClientSide()) {
                    WitheredClawEvents.onDragonImpact(this);
                }
            }
            // 从龙入地第一刻起逐 tick 续震动，直到整条龙完全消失才停
            if (this.age >= DRAGON_DIVE_TICKS && this.age < DRAGON_MAX_LIFE
                && this.level() instanceof ServerLevel sl) {
                WitheredShakeNetwork.broadcast(sl, this.position(), 48.0D,
                    1.35F, this.age == DRAGON_MAX_LIFE - 1 ? 1 : 3);
            }
            // 下坠/钻地全程持续出伤：每 10 tick（0.5 秒）额外 10 点伤害
            if (this.age > DRAGON_DIVE_TICKS
                && (this.age - DRAGON_DIVE_TICKS) % 10 == 0
                && !this.level().isClientSide()) {
                WitheredClawEvents.onDragonSustainedDamage(this);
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
            // 整条木龙猛砸触地：三倍音量原版 block.wood.break 密集叠加
            playWoodBreakChorus(sl, this.getX(), this.getY(), this.getZ(),
                48, 3.90F, 5.40F, 6.5D);
            // 原版金合欢木屑环形冲击波：贴地高速横向炸开
            for (int i = 0; i < 240; i++) {
                double a = (i / 240.0D) * Math.PI * 2.0D;
                double r = 1.6D + sl.getRandom().nextDouble() * 3.2D;
                sl.sendParticles(i % 2 == 0 ? ACACIA_LOG_CHIPS : ACACIA_WOOD_CHIPS,
                    this.getX() + Math.cos(a) * r, this.getY() + 0.4D,
                    this.getZ() + Math.sin(a) * r, 1,
                    Math.cos(a) * 12.0D, 2.4D, Math.sin(a) * 12.0D, 0.06D);
            }
            // 铺天盖地带木纹的金合欢木屑向上飞溅 + 少量枯木灵光点缀
            sl.sendParticles(ACACIA_LOG_CHIPS,
                this.getX(), this.getY() + 1.0D, this.getZ(), 192,
                8.0D, 7.0D, 8.0D, 0.07D);
            sl.sendParticles(ACACIA_WOOD_CHIPS,
                this.getX(), this.getY() + 1.2D, this.getZ(), 144,
                6.5D, 5.5D, 6.5D, 0.07D);
            sl.sendParticles(ParticleTypes.CRIMSON_SPORE,
                this.getX(), this.getY() + 2.0D, this.getZ(), 64,
                4.0D, 2.2D, 4.0D, 0.03D);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}
