package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 「雪国胜利之剑」的剑灵实体：不可被攻击、无碰撞、无重力，始终由服务端驱动位置。
 *
 * <p>三种状态：
 * <ul>
 *   <li>{@link #STATE_FOLLOW}：漂浮在主人身边，持续扫描主人准星瞄准方向上的敌人并锁定；</li>
 *   <li>{@link #STATE_STRIKE}：响应右键，高速飞向锁定目标身边并完成一次范围横扫；</li>
 *   <li>{@link #STATE_BLOCK}：响应即将落到主人身上的攻击，瞬移到主人受击方向身前格挡并停留片刻。</li>
 * </ul>
 * 位置、状态与锁定目标都通过实体同步数据自动广播给附近客户端，供渲染器与粒子使用。
 */
public class SnowlandVictorySwordEntity extends Entity {
    public static final byte STATE_FOLLOW = 0;
    public static final byte STATE_STRIKE = 1;
    public static final byte STATE_BLOCK = 2;

    /** 锁定准星方向敌人的最远距离。 */
    public static final double TARGET_RANGE = 32.0D;
    /** 格挡姿态保持的时长（tick）。 */
    private static final int BLOCK_HOLD_TICKS = 10;
    /** 剑灵飞向目标的速度（格 / tick）：足够慢，玩家能清楚看到飞行轨迹。 */
    private static final double STRIKE_SPEED = 0.9D;
    /** 飞向目标的最长耗时（tick），防止目标持续远离时一直不结算。 */
    private static final int STRIKE_MAX_TICKS = 70;
    /** 结束横扫 / 格挡后飞回主人身边的速度（格 / tick）。 */
    private static final double RETURN_SPEED = 1.25D;
    /** 锁定目标身上白色描边（发光效果）的刷新时长（tick）。 */
    private static final int GLOW_DURATION_TICKS = 30;
    /** 格挡时围绕剑身迸散的冰蓝尘雾粒子。 */
    private static final DustParticleOptions BLOCK_DUST = new DustParticleOptions(0xBFEFFF, 1.25F);
    private static final DustParticleOptions BLOCK_DUST_DEEP = new DustParticleOptions(0x6FC8F0, 1.7F);
    /** 剑灵飞行轨迹上残留的稀疏粒子。 */
    private static final DustParticleOptions TRAIL_BLUE = new DustParticleOptions(0xA8E4FF, 1.15F);
    private static final DustParticleOptions TRAIL_WHITE = new DustParticleOptions(0xFFFFFF, 0.95F);

    private static final String OWNER_KEY = "end_reverie_victory_sword_owner";
    private static final String OWNER_ID_KEY = "end_reverie_victory_sword_owner_id";

    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
        SynchedEntityData.defineId(SnowlandVictorySwordEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_STATE =
        SynchedEntityData.defineId(SnowlandVictorySwordEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
        SynchedEntityData.defineId(SnowlandVictorySwordEntity.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private int strikeTargetId = -1;
    private int strikeAge;
    private long strikeReadyTick;
    private int blockAge;
    private Vec3 blockPosition = Vec3.ZERO;
    /** 当前被我们打上白色描边的目标 id，用于换目标 / 丢失时移除描边。 */
    private int glowTargetId = -1;
    /** 飞行弧线：起点、水平侧向单位向量、弧度幅度、预计总刻数与当前进度。 */
    private Vec3 strikeStart = Vec3.ZERO;
    private Vec3 strikeArcSide = Vec3.ZERO;
    private double strikeAmplitude;
    private int strikeDurationTicks;
    private double strikeProgress;

    public SnowlandVictorySwordEntity(EntityType<? extends SnowlandVictorySwordEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    public void bindOwner(ServerPlayer player) {
        this.ownerUuid = player.getUUID();
        this.entityData.set(DATA_OWNER_ID, player.getId());
    }

    public boolean isOwnedBy(Player player) {
        if (player == null) return false;
        if (this.entityData.get(DATA_OWNER_ID) == player.getId()) return true;
        return this.ownerUuid != null && this.ownerUuid.equals(player.getUUID());
    }

    /** 主人当前是否正处于剑灵状态（客户端也用于隐藏手持武器与显示粒子）。 */
    public static SnowlandVictorySwordEntity findOwned(Level level, Player player) {
        if (level == null || player == null) return null;
        for (SnowlandVictorySwordEntity sword : level.getEntitiesOfClass(
            SnowlandVictorySwordEntity.class, player.getBoundingBox().inflate(64.0D))) {
            if (sword.isOwnedBy(player)) return sword;
        }
        return null;
    }

    public byte getSwordState() {
        return this.entityData.get(DATA_STATE);
    }

    public int getLockedTargetId() {
        return this.entityData.get(DATA_TARGET_ID);
    }

    public int getOwnerEntityIdForRender() {
        return this.entityData.get(DATA_OWNER_ID);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER_ID, -1);
        builder.define(DATA_STATE, STATE_FOLLOW);
        builder.define(DATA_TARGET_ID, -1);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void push(Entity entity) {
        // 剑灵无敌且不受实体挤压
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        String raw = input.getStringOr(OWNER_KEY, "");
        if (raw.isEmpty()) {
            this.ownerUuid = null;
        } else {
            try {
                this.ownerUuid = UUID.fromString(raw);
            } catch (IllegalArgumentException ignored) {
                this.ownerUuid = null;
            }
        }
        this.entityData.set(DATA_OWNER_ID, input.getIntOr(OWNER_ID_KEY, -1));
        // 重新加载后回到跟随状态，避免残留的飞行/格挡状态卡住
        this.entityData.set(DATA_STATE, STATE_FOLLOW);
        this.entityData.set(DATA_TARGET_ID, -1);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        if (this.ownerUuid != null) output.putString(OWNER_KEY, this.ownerUuid.toString());
        output.putInt(OWNER_ID_KEY, this.entityData.get(DATA_OWNER_ID));
    }

    @Override
    public void tick() {
        super.tick();
        Level level = this.level();
        if (level.isClientSide()) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) return;
        ServerPlayer owner = this.resolveOwner(serverLevel);
        if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != serverLevel) {
            this.discard();
            return;
        }
        this.ownerUuid = owner.getUUID();
        switch (this.getSwordState()) {
            case STATE_STRIKE -> this.tickStrike(serverLevel, owner);
            case STATE_BLOCK -> this.tickBlock(serverLevel, owner);
            default -> this.tickFollow(serverLevel, owner);
        }
    }

    private ServerPlayer resolveOwner(ServerLevel level) {
        if (this.ownerUuid == null) return null;
        return level.getServer().getPlayerList().getPlayer(this.ownerUuid);
    }

    /** 剑灵漂浮在玩家右侧前方的位置（含上下呼吸浮动）。 */
    public static Vec3 followPosition(ServerPlayer owner) {
        float yaw = owner.getYRot() * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0.0D, -Mth.sin(yaw));
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0D, Mth.cos(yaw));
        float bob = Mth.sin((owner.tickCount + owner.getId() * 3) * 0.13F) * 0.05F;
        // 右前方、略低于视线：第一人称下完整落在画面右下角，不遮挡准星
        return owner.getEyePosition()
            .add(right.scale(0.68D))
            .add(forward.scale(0.42D))
            .add(0.0D, -0.10D + bob, 0.0D);
    }

    private void tickFollow(ServerLevel level, ServerPlayer owner) {
        // 目标丢失时立刻清除；正常情况下每 2 tick 重新对准准星方向检索一次
        int current = this.entityData.get(DATA_TARGET_ID);
        if (current != -1) {
            Entity e = level.getEntity(current);
            if (!(e instanceof LivingEntity living) || !isValidTarget(owner, living)) {
                if (e instanceof LivingEntity livingOld) {
                    livingOld.removeEffect(MobEffects.GLOWING);
                }
                this.entityData.set(DATA_TARGET_ID, -1);
                this.glowTargetId = -1;
                current = -1;
            }
        }
        if (current == -1 || (level.getGameTime() & 1L) == 0L) {
            this.updateLockedTarget(level, owner);
        }

        Vec3 desired = followPosition(owner);
        double distSqr = this.position().distanceToSqr(desired);
        if (distSqr > 9.0D) {
            // 刚结束横扫 / 格挡：以固定速度飞回玩家身边，过程清晰可见
            this.moveLinear(desired, RETURN_SPEED);
        } else {
            this.moveToward(desired, 0.55D);
        }
        this.setYRot(owner.getYRot());
        this.setXRot(0.0F);
    }

    private void moveToward(Vec3 target, double factor) {
        Vec3 current = this.position();
        if (current.distanceToSqr(target) > 900.0D) {
            this.setPos(target.x, target.y, target.z);
            return;
        }
        Vec3 next = current.lerp(target, factor);
        this.setPos(next.x, next.y, next.z);
    }

    /** 朝目标沿直线以固定速度（格 / tick）移动，最多走满这一步。 */
    private void moveLinear(Vec3 target, double speed) {
        Vec3 current = this.position();
        Vec3 delta = target.subtract(current);
        double dist = delta.length();
        if (dist < 1.0E-4D) return;
        if (dist <= speed) {
            this.setPos(target.x, target.y, target.z);
            return;
        }
        Vec3 step = delta.scale(speed / dist);
        this.setPos(current.x + step.x, current.y + step.y, current.z + step.z);
    }

    private static boolean isValidTarget(ServerPlayer owner, LivingEntity candidate) {
        if (candidate == owner || !candidate.isAlive() || candidate.isSpectator()) return false;
        if (owner.isAlliedTo(candidate)) return false;
        if (candidate instanceof Player p && p.isCreative()) return false;
        return true;
    }

    /** 在玩家准星方向约 ±12° 的锥形范围内，选取最贴近准星且可见的敌人。 */
    private void updateLockedTarget(ServerLevel level, ServerPlayer owner) {
        Vec3 eye = owner.getEyePosition();
        Vec3 look = owner.getLookAngle();
        AABB search = new AABB(eye, eye.add(look.scale(TARGET_RANGE))).inflate(6.0D);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, search,
            candidate -> isValidTarget(owner, candidate))) {
            Vec3 center = e.getBoundingBox().getCenter();
            Vec3 offset = center.subtract(eye);
            double dist = offset.length();
            if (dist < 1.0D || dist > TARGET_RANGE) continue;
            double along = offset.dot(look);
            if (along <= 0.5D) continue;
            double perp = offset.subtract(look.scale(along)).length();
            double allowed = 0.75D + along * 0.22D;
            if (perp > allowed) continue;
            if (!owner.hasLineOfSight(e)) continue;
            double score = perp / allowed + dist * 0.002D;
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        int id = best == null ? -1 : best.getId();
        if (this.entityData.get(DATA_TARGET_ID) != id) {
            this.entityData.set(DATA_TARGET_ID, id);
        }
        // 参考「恸哭吧，霜天中的小世界。」的锁定标记：给锁定目标挂上发光效果，呈现白色描边
        if (this.glowTargetId != id) {
            if (this.glowTargetId != -1) {
                Entity old = level.getEntity(this.glowTargetId);
                if (old instanceof LivingEntity oldLiving) {
                    oldLiving.removeEffect(MobEffects.GLOWING);
                }
            }
            this.glowTargetId = id;
        }
        if (best != null) {
            best.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_DURATION_TICKS, 0, false, false));
        }
    }

    /** 主人按下右键且已锁定敌人：开始飞向目标并横扫。 */
    public boolean orderStrike(ServerPlayer owner) {
        if (!(this.level() instanceof ServerLevel level)) return false;
        if (this.getSwordState() != STATE_FOLLOW) return false;
        long now = level.getGameTime();
        if (now < this.strikeReadyTick) return false;
        int targetId = this.entityData.get(DATA_TARGET_ID);
        Entity target = targetId < 0 ? null : level.getEntity(targetId);
        if (!(target instanceof LivingEntity living) || !isValidTarget(owner, living)) {
            this.updateLockedTarget(level, owner);
            targetId = this.entityData.get(DATA_TARGET_ID);
            target = targetId < 0 ? null : level.getEntity(targetId);
            if (!(target instanceof LivingEntity living2) || !isValidTarget(owner, living2)) {
                return false;
            }
        }
        this.strikeTargetId = targetId;
        this.strikeAge = 0;
        this.strikeStart = this.position();
        this.strikeProgress = 0.0D;
        this.strikeDurationTicks = 0;
        this.strikeArcSide = Vec3.ZERO;
        this.strikeAmplitude = 0.0D;
        this.entityData.set(DATA_STATE, STATE_STRIKE);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 1.4F);
        return true;
    }

    private void tickStrike(ServerLevel level, ServerPlayer owner) {
        Entity entity = level.getEntity(this.strikeTargetId);
        if (!(entity instanceof LivingEntity target) || !isValidTarget(owner, target)) {
            this.entityData.set(DATA_STATE, STATE_FOLLOW);
            this.strikeTargetId = -1;
            return;
        }
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_DURATION_TICKS, 0, false, false));
        Vec3 center = target.getBoundingBox().getCenter();
        Vec3 toTarget = center.subtract(owner.getEyePosition());
        Vec3 flat = new Vec3(toTarget.x, 0.0D, toTarget.z);
        if (flat.lengthSqr() < 1.0E-4D) {
            Vec3 look = owner.getLookAngle();
            flat = new Vec3(look.x, 0.0D, look.z);
            if (flat.lengthSqr() < 1.0E-4D) flat = new Vec3(0.0D, 0.0D, 1.0D);
        }
        flat = flat.normalize();
        Vec3 side = new Vec3(-flat.z, 0.0D, flat.x).scale(1.15D);
        Vec3 destination = center.add(side).add(0.0D, 0.15D, 0.0D);
        double distance = this.position().distanceTo(destination);
        if (this.strikeDurationTicks <= 0) {
            // 首次进入飞行：估算总刻数（保持 0.9 格/刻的可见速度），并确定弧线偏向与幅度
            this.strikeDurationTicks = Math.max(5, (int) Math.ceil(distance / STRIKE_SPEED));
            this.strikeProgress = 0.0D;
            Vec3 arcDir = new Vec3(destination.x - this.strikeStart.x, 0.0D, destination.z - this.strikeStart.z);
            if (arcDir.lengthSqr() < 1.0E-4D) arcDir = flat;
            arcDir = arcDir.normalize();
            double sideSign = (this.getId() & 1) == 0 ? 1.0D : -1.0D;
            this.strikeArcSide = new Vec3(-arcDir.z, 0.0D, arcDir.x).scale(sideSign);
            // 弧线横向鼓出的幅度随距离增大，限制在 1.2~2.2 格之间
            this.strikeAmplitude = Mth.clamp(distance * 0.16D, 1.15D, 2.2D);
        }
        // 沿起点 -> 目标侧旁的弧线推进：横向鼓出 sin(pi*s)，并带一点上拱
        this.strikeProgress = Math.min(1.0D, this.strikeProgress + 1.0D / this.strikeDurationTicks);
        double s = this.strikeProgress;
        double bend = Math.sin(Math.PI * s);
        Vec3 nextPos = this.strikeStart.lerp(destination, s)
            .add(this.strikeArcSide.scale(this.strikeAmplitude * bend))
            .add(0.0D, 0.35D * bend, 0.0D);
        this.setPos(nextPos.x, nextPos.y, nextPos.z);
        // 剑锋（剑尖）始终指向目标：用实体朝向描述「从当前位置指向目标中心」的方向，渲染器据此对齐剑尖
        Vec3 aim = center.subtract(this.position());
        double aimHoriz = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
        this.setYRot((float) (Mth.atan2(aim.z, aim.x) * (180.0D / Math.PI)) - 90.0F);
        this.setXRot((float) (-Math.atan2(aim.y, Math.max(aimHoriz, 1.0E-4D)) * (180.0D / Math.PI)));
        // 轨迹残留稀疏粒子：每刻 2 粒冰蓝尘雾，隔刻 1 粒白色亮点
        Vec3 trail = this.position();
        level.sendParticles(TRAIL_BLUE, trail.x, trail.y, trail.z, 2, 0.05D, 0.05D, 0.05D, 0.01D);
        if ((this.strikeAge & 1) == 0) {
            level.sendParticles(TRAIL_WHITE, trail.x, trail.y, trail.z, 1, 0.04D, 0.04D, 0.04D, 0.0D);
        }
        this.strikeAge++;

        if (this.strikeProgress >= 1.0D || distance <= 0.6D || this.strikeAge >= STRIKE_MAX_TICKS) {
            SnowlandVictoryCombat.performSweep(level, owner, target, center);
            this.entityData.set(DATA_STATE, STATE_FOLLOW);
            this.entityData.set(DATA_TARGET_ID, -1);
            this.strikeTargetId = -1;
            this.strikeReadyTick = level.getGameTime() + SnowlandVictoryCombat.STRIKE_COOLDOWN_TICKS;
        }
    }

    /** 主人即将受击：瞬移到受击方向身前并进入短暂格挡姿态。 */
    public void startBlock(long now, Vec3 position, Vec3 incomingDir) {
        this.blockPosition = position;
        this.blockAge = 0;
        this.setPos(position.x, position.y, position.z);
        this.setYRot((float) (Mth.atan2(incomingDir.z, incomingDir.x) * (180.0D / Math.PI)) - 90.0F);
        this.setXRot(0.0F);
        this.entityData.set(DATA_STATE, STATE_BLOCK);
    }

    private void tickBlock(ServerLevel level, ServerPlayer owner) {
        this.blockAge++;
        // 格挡时剑身轻微颤动，随后自动回到玩家身边
        double shake = Mth.sin(this.blockAge * 2.1F) * 0.025D;
        this.setPos(this.blockPosition.x + shake, this.blockPosition.y, this.blockPosition.z - shake);
        // 格挡过程中围绕剑身持续迸散冰蓝/白色粒子：起手一圈爆发，随后每刻向剑身四周散开
        Vec3 pos = this.position();
        if (this.blockAge == 1) {
            level.sendParticles(BLOCK_DUST, pos.x, pos.y, pos.z, 26, 0.30D, 0.60D, 0.30D, 0.10D);
            level.sendParticles(BLOCK_DUST_DEEP, pos.x, pos.y, pos.z, 14, 0.24D, 0.55D, 0.24D, 0.16D);
            level.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y, pos.z, 10, 0.26D, 0.50D, 0.26D, 0.04D);
        }
        level.sendParticles(BLOCK_DUST, pos.x, pos.y, pos.z, 4, 0.16D, 0.52D, 0.16D, 0.05D);
        level.sendParticles(BLOCK_DUST_DEEP, pos.x, pos.y, pos.z, 2, 0.12D, 0.48D, 0.12D, 0.08D);
        if ((this.blockAge & 1) == 0) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y, pos.z, 2, 0.18D, 0.46D, 0.18D, 0.03D);
        }
        if (this.blockAge >= BLOCK_HOLD_TICKS) {
            this.entityData.set(DATA_STATE, STATE_FOLLOW);
        }
    }
}
