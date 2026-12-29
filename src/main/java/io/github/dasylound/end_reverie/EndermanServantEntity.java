package io.github.dasylound.end_reverie;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 末影仆从：全部数值与末影人完全相等（EnderMan.createAttributes()），
 * 蓝色眼睛 + 蓝色粒子（由 FrenziedEndermanPortalMixin 与 EndermanServantEyesLayer 实现）。
 * 攻击所有攻击召唤者的生物，以及召唤者所攻击的生物；可受下蹲左键标记指引前往指定格子。
 * 战斗中定期投掷末影珍珠补伤：命中敌人造成自身普攻一半的伤害，且不触发任何传送。
 */
public class EndermanServantEntity extends EnderMan {

    private static final String OWNER_KEY = "end_reverie_servant_owner";
    private static final String MARK_KEY = "end_reverie_servant_mark";
    private static final String FOLLOW_KEY = "end_reverie_servant_following";

    /** 无归属范围伤害（如无实体来源的武器 AOE）结算期间标记当前施害者，供本类免伤判定。 */
    private static final ThreadLocal<UUID> ACTIVE_OWNER_DAMAGE = new ThreadLocal<>();

    private UUID ownerId;
    private BlockPos markPos;
    private boolean following;
    private int regenTick;
    private int followTick;
    private int pearlTick;

    public EndermanServantEntity(EntityType<? extends EnderMan> type, Level level) {
        super(type, level);
        // 常驻、有名有姓的召唤物
        this.setPersistenceRequired();
        this.setCustomName(Component.translatable("entity.end_reverie.enderman_servant"));
        this.setCustomNameVisible(true);
    }

    /** 数值同末影人，额外 +6 点护甲值。 */
    public static AttributeSupplier.Builder createAttributes() {
        return EnderMan.createAttributes().add(Attributes.ARMOR, 6.0D);
    }

    /** 死亡之前绝不自然消失：四层保险，任何距离/区块/存档加载规则都不能刷掉仆从。 */
    @Override
    public void checkDespawn() {}

    @Override
    public boolean isPersistenceRequired() {
        return true;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** 召唤者发起的无归属范围伤害期间，临时声明施害者，让仆从免伤同样生效。 */
    public static void withOwnerDamage(UUID owner, Runnable action) {
        if (owner == null) {
            action.run();
            return;
        }
        UUID previous = ACTIVE_OWNER_DAMAGE.get();
        ACTIVE_OWNER_DAMAGE.set(owner);
        try {
            action.run();
        } finally {
            if (previous == null) ACTIVE_OWNER_DAMAGE.remove();
            else ACTIVE_OWNER_DAMAGE.set(previous);
        }
    }

    /** 供召唤者自己的范围技能快速排除己方仆从（含狂暴仆从子类）。 */
    public static boolean isOwnedServantOf(LivingEntity candidate, UUID ownerId) {
        return ownerId != null && candidate instanceof EndermanServantEntity servant
            && servant.isOwnedBy(ownerId);
    }

    /** 实体是否归属召唤者：本人，或其发射的投射物、其召唤的实体（沿归属链最多追溯 4 层）。 */
    private boolean ownedBy(Entity entity) {
        if (entity == null || this.ownerId == null) return false;
        if (this.ownerId.equals(entity.getUUID())) return true;
        Entity current = entity;
        for (int depth = 0; depth < 4; depth++) {
            Entity parent = null;
            if (current instanceof Projectile projectile) parent = projectile.getOwner();
            else if (current instanceof OwnableEntity ownable) parent = ownable.getOwner();
            if (parent == null) return false;
            if (this.ownerId.equals(parent.getUUID())) return true;
            current = parent;
        }
        return false;
    }

    /** 伤害是否来自召唤者本人、其投射物/爆炸/召唤物，或其正在结算的无归属范围伤害。 */
    public boolean isDamageFromOwner(DamageSource source) {
        if (source == null || this.ownerId == null) return false;
        UUID active = ACTIVE_OWNER_DAMAGE.get();
        if (active != null && this.ownerId.equals(active)) return true;
        return ownedBy(source.getDirectEntity()) || ownedBy(source.getEntity());
    }

    /** 主人免伤结界：召唤者的一切伤害（墨均裁决、近战、光束、投射物、爆炸、范围技等）都无法伤到仆从。 */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (isDamageFromOwner(source)) return false;
        return super.hurtServer(level, source, amount);
    }

    /** 攻击命中敌人固定回复 1 点血。 */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit) this.heal(1.0F);
        return hit;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0, 0.0F));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class,
            10, true, false, (living, lvl) -> this.isEnemyOfOwner(living)));
    }

    /** 粒子颜色：普通仆从蓝色，狂暴仆从红色。 */
    public int getAuraColor() {
        return 0x2E9BFF;
    }

    /** 不随机搬走玩家方块。 */
    @Override
    public BlockState getCarriedBlock() {
        return null;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public UUID getOwnerId() {
        return this.ownerId;
    }

    public boolean isOwnedBy(UUID id) {
        return id != null && id.equals(this.ownerId);
    }

    public void setMarkPos(BlockPos pos) {
        this.markPos = pos == null ? null : pos.immutable();
    }

    public BlockPos getMarkPos() {
        return this.markPos;
    }

    /** 召回后开启：持续跟着主人行动，直到重新用下蹲左键点方块标记位置。 */
    public void setFollowing(boolean following) {
        this.following = following;
        this.followTick = 0;
    }

    public boolean isFollowing() {
        return this.following;
    }

    /** 普通仆从：只攻击攻击召唤者的生物，以及召唤者主动攻击过的生物。 */
    protected boolean isEnemyOfOwner(LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive()) return false;
        if (candidate instanceof EndermanServantEntity) return false;
        if (this.ownerId != null && candidate.getUUID().equals(this.ownerId)) return false;
        return EndermanStaffEvents.isOwnerEnemy(this.ownerId, candidate);
    }

    /** 珍珠的合法目标：当前仇恨目标或召唤者敌人表里的生物；绝不误伤主人与其它仆从。 */
    public boolean isPearlEnemy(LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive()) return false;
        if (candidate == this || candidate instanceof EndermanServantEntity) return false;
        if (this.ownerId != null && candidate.getUUID().equals(this.ownerId)) return false;
        return candidate == this.getTarget() || isEnemyOfOwner(candidate);
    }

    /** 投掷间隔（tick）：普通仆从 3 秒，狂暴仆从覆写为 2 秒。 */
    protected int getPearlCooldown() {
        return 60;
    }

    /** 远程补伤：3~16 格且有视线时向目标抛出末影珍珠，伤害为自身普攻的一半。 */
    private void tryThrowPearl() {
        LivingEntity target = this.getTarget();
        if (target == null || !isPearlEnemy(target)) return;
        double dist = this.position().distanceTo(target.position());
        if (dist < 3.0D || dist > 16.0D || !this.hasLineOfSight(target)) return;
        if (++this.pearlTick < this.getPearlCooldown()) return;
        this.pearlTick = 0;
        if (!(this.level() instanceof ServerLevel level)) return;

        float damage = (float) (this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.5D);
        ServantEnderPearlEntity pearl = new ServantEnderPearlEntity(
            EndReverie.SERVANT_ENDER_PEARL.get(), this, level, damage);
        Vec3 from = this.getEyePosition().add(this.getViewVector(1.0F).scale(0.65D));
        pearl.setPos(from.x, from.y, from.z);
        Vec3 aim = target.getEyePosition().subtract(from);
        // 弹道补偿：ThrowableProjectile 默认每 tick 下坠 0.03，按飞行 tick 数反推抬高量
        double travelTicks = aim.length() / 1.15D;
        double lift = Math.min(4.0D, 0.5D * 0.03D * travelTicks * travelTicks);
        pearl.shoot(aim.x, aim.y + lift, aim.z, 1.15F, 0.12F);
        level.addFreshEntity(pearl);
        level.playSound(null, from.x, from.y, from.z,
            SoundEvents.ENDER_PEARL_THROW, SoundSource.HOSTILE, 0.7F, 1.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        tryThrowPearl();
        // 每秒回复 5 点血（20 tick）
        if (++this.regenTick >= 20) {
            this.regenTick = 0;
            if (this.getHealth() < this.getMaxHealth()) this.heal(5.0F);
            this.setPersistenceRequired();
        }
        if (this.markPos != null) {
            followMark();
        } else if (this.following) {
            followOwner();
        }
    }

    /** 跟随模式：远处以末影人式瞬移赶路，近处用寻路贴着主人走；主人离线/异维度则原地待命，绝不消失。 */
    private void followOwner() {
        if (!(this.level() instanceof ServerLevel serverLevel) || this.ownerId == null) return;
        Player owner = serverLevel.getServer().getPlayerList().getPlayer(this.ownerId);
        if (owner == null || !owner.isAlive()) return;
        if (owner.level() != this.level()) {
            // 主人换了维度：跟随模式要连维度一起跟过去，仆从绝不被丢下或自然消失
            if (owner.level() instanceof ServerLevel target && this.tickCount % 40 == 0) {
                this.teleportTo(target, owner.getX() + 2.0D, owner.getY(), owner.getZ() + 2.0D,
                    java.util.Set.of(), this.getYRot(), this.getXRot(), false);
            }
            return;
        }
        double dist = this.position().distanceTo(owner.position());
        if (dist > 28.0D) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double x = owner.getX() + Math.cos(angle) * 2.0D;
            double z = owner.getZ() + Math.sin(angle) * 2.0D;
            BlockPos feet = BlockPos.containing(x, owner.getY(), z);
            double y = owner.getY();
            for (int up = 0; up < 5; up++) {
                BlockPos base = feet.above(up);
                if (!serverLevel.getBlockState(base).blocksMotion()
                    && !serverLevel.getBlockState(base.above()).blocksMotion()
                    && !serverLevel.getBlockState(base.above(2)).blocksMotion()) {
                    y = base.getY();
                    break;
                }
            }
            this.teleportTo(x, y, z);
            this.getNavigation().stop();
            serverLevel.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(
                net.minecraft.core.particles.ParticleTypes.ENTITY_EFFECT, this.getAuraColor()),
                x, y + 1.0D, z, 16, 0.4D, 0.6D, 0.4D, 0.02D);
        } else if (dist > 3.0D && ++this.followTick >= 10) {
            this.followTick = 0;
            this.getNavigation().moveTo(owner.getX(), owner.getY(), owner.getZ(), 1.3D);
        }
    }

    /** 下蹲左键标记后，引导仆从前往标记格子（远距离以末影人瞬移方式赶路）。 */
    private void followMark() {
        BlockPos mark = this.markPos;
        if (mark == null) return;
        double dx = mark.getX() + 0.5D - this.getX();
        double dz = mark.getZ() + 0.5D - this.getZ();
        double horizontal = Math.hypot(dx, dz);
        if (horizontal <= 1.6D) {
            this.markPos = null;
            return;
        }
        if (horizontal > 18.0D) {
            this.teleportTo(mark.getX() + 0.5D,
                Math.max(this.level().getMinY() + 2, mark.getY() + 1.0D),
                mark.getZ() + 0.5D);
            this.getNavigation().stop();
        } else {
            this.getNavigation().moveTo(mark.getX() + 0.5D, mark.getY(), mark.getZ() + 0.5D, 1.35D);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String ownerRaw = input.getStringOr(OWNER_KEY, "");
        if (ownerRaw.isEmpty()) {
            this.ownerId = null;
        } else {
            try {
                this.ownerId = UUID.fromString(ownerRaw);
            } catch (IllegalArgumentException ignored) {
                this.ownerId = null;
            }
        }
        this.following = input.getBooleanOr(FOLLOW_KEY, false);
        String raw = input.getStringOr(MARK_KEY, "");
        if (raw.isEmpty()) {
            this.markPos = null;
        } else {
            String[] parts = raw.split(",");
            if (parts.length == 3) {
                try {
                    this.markPos = new BlockPos(Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                } catch (NumberFormatException ignored) {
                    this.markPos = null;
                }
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (this.ownerId != null) output.putString(OWNER_KEY, this.ownerId.toString());
        output.putBoolean(FOLLOW_KEY, this.following);
        if (this.markPos != null) {
            output.putString(MARK_KEY,
                this.markPos.getX() + "," + this.markPos.getY() + "," + this.markPos.getZ());
        }
    }
}
