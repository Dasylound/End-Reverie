package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 高级吸血鬼：被银套装克制但抗性更强的强化人形怪物。
 * 数值：100 血 / 14 攻 / 10 护甲 / 0.5 移速 / 0.8 击退抗性 / 追踪 45 / 攻击间隔 1.5 秒（30 tick）。
 * 银克制走 {@link VampireTier#ADVANCED}（削弱版）。
 *
 * 五种攻击方式在对敌时随机排列、没有顺序，各自独立冷却：
 * 1. 召唤 5 只下级吸血鬼（10 秒；第二次及以上使用需等上一批下级吸血鬼全部死亡）
 * 2. 召唤 7 只喋血蝙蝠 + 附近 20×20×20 格玩家失明（10 秒；第二次及以上使用需等上一批蝙蝠全部死亡）
 * 两式召唤各自独立锁定：首次使用无限制，之后必须等该式上一批召唤物全部死亡才能再次释放。
 * 3. 蓄力（参考弩装填 1 秒）投掷黑色魔法球，紫色粒子 + 击退 + 5 伤（6 秒）
 * 4. 召唤唤魔者式红色地刺（6 秒）
 * 5. 靠近目标快速挥击手杖，15 点伤害（1.5 秒，受全局节流）
 * 全局攻击节流 1.5 秒；蓄力期间显示抬手与紫色粒子。
 *
 * 银十字架契约：手持银十字架右键未绑定的高级吸血鬼，可用 1 复活图腾或一半生命上限买断敌对状态；
 * 交易后仅与该玩家绑定（一只高级吸血鬼只与一名玩家交易，一名玩家可契约多只），
 * 成为友方单位后攻击契约玩家所攻击的敌人，并可通过吸取契约玩家生命值或接受治疗药水回复生命。
 */
public class AdvancedVampireEntity extends PathfinderMob {

    private static final int GLOBAL_ATTACK_INTERVAL = 30; // 1.5 秒
    private static final int CD_SUMMON_VAMPIRES = 200;    // 10 秒
    private static final int CD_SUMMON_BATS = 200;        // 10 秒
    private static final int CD_MAGIC_ORB = 120;          // 6 秒
    private static final int CD_SPIKES = 120;             // 6 秒
    private static final int CHARGE_TICKS = 20;           // 1 秒蓄力
    private static final int BLINDNESS_TICKS = 160;       // 8 秒失明
    private static final int STAFF_REACH_SQ = 9;          // 3 格内可挥杖
    private static final int MARK_DURATION = 600;         // 玩家攻击标记的敌人记忆 30 秒
    private static final int PASSIVE_DRAIN_INTERVAL = 40; // 濒危时每 2 秒自动吸取契约玩家 1 点生命
    private static final float PASSIVE_DRAIN_HP = 1.0F;
    private static final float ACTIVE_DRAIN_HP = 2.0F;    // 右键银十字架主动输血 2 点
    private static final float MIN_PLAYER_HEALTH = 2.0F;  // 吸血不把契约玩家吸死（保底 1 颗心）
    private static final double FOLLOW_START_DIST_SQ = 16.0D;   // 4 格内不再挤向契约者
    private static final double TELEPORT_DIST_SQ = 1024.0D;     // 超过 32 格（或跨维度）刷新到契约者附近
    private static final double FOLLOW_SPEED = 1.5D;            // 跟随移动速度倍率
    private static final DustParticleOptions DRAIN_PARTICLE = new DustParticleOptions(0xB01A2A, 1.0F);

    private final int[] cooldowns = new int[5];
    /** 最近一次召唤出的下级吸血鬼 UUID：该批未全部死亡前不能再放第一式 */
    private final List<UUID> lastVampireSummon = new ArrayList<>();
    /** 最近一次召唤出的喋血蝙蝠 UUID：该批未全部死亡前不能再放第二式 */
    private final List<UUID> lastBatSummon = new ArrayList<>();
    /** 蓄力剩余 tick，>0 表示正在蓄力（第三式） */
    private int chargeTicks = 0;
    /** 蓄力结束瞬间待发射的目标 */
    private LivingEntity chargeTarget;
    /** 已缔结契约的玩家 UUID，null 表示仍为敌对（回归野生） */
    private UUID boundPlayerUUID;
    /** 契约缔结时契约玩家的死亡代次，用于玩家死亡后自动解绑 */
    private int boundContractGeneration = -1;
    /** /stop 指令标记为友方的其他玩家 UUID（由契约玩家指定） */
    private final Set<UUID> friendlyPlayers = new HashSet<>();
    /** 契约玩家攻击过的敌人（友方单位当前追击目标） */
    private LivingEntity markedEnemy;
    private int markTimer = 0;
    /** 被动吸取玩家生命值的冷却 */
    private int drainCooldown = 0;

    public AdvancedVampireEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    /** 100 血 / 14 攻 / 10 护甲 / 0.5 移速 / 0.8 击退抗性 / 追踪 45 / 攻速 1.0（间隔由 AI 控制） */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 100.0D)
            .add(Attributes.ATTACK_DAMAGE, 14.0D)
            .add(Attributes.ARMOR, 10.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.5D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D)
            .add(Attributes.FOLLOW_RANGE, 45.0D)
            .add(Attributes.ATTACK_SPEED, 1.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new AdvancedVampireAttackGoal());
        this.goalSelector.addGoal(2, new FollowBoundPlayerGoal());
        this.goalSelector.addGoal(3, new RandomStrollGoal(this, 0.8D));
        // 友方契约：追击契约玩家所攻击的敌人
        this.targetSelector.addGoal(0, new AlliedMarkTargetGoal());
        // 敌对目标：仅在未缔结契约时生效；最高仇恨狼人优先于其他目标
        this.targetSelector.addGoal(1, new HostileOnlyTargetGoal(this,
            new NearestAttackableTargetGoal<>(this, WerewolfEntity.class, 10, false, false, null)));
        this.targetSelector.addGoal(2, new HostileOnlyTargetGoal(this,
            new SilverAwareTargetGoal<>(this, Player.class, true, true)));
        this.targetSelector.addGoal(3, new HostileOnlyTargetGoal(this,
            new SilverAwareTargetGoal<>(this, Villager.class, true, true)));
        this.targetSelector.addGoal(4, new HostileOnlyTargetGoal(this,
            new SilverAwareTargetGoal<>(this, IronGolem.class, true, true)));
    }

    /** 将敌对目标选择器包装为「仅未交易时启用」 */
    private static class HostileOnlyTargetGoal extends TargetGoal {
        private final TargetGoal delegate;
        private final AdvancedVampireEntity vampire;

        HostileOnlyTargetGoal(AdvancedVampireEntity vampire, TargetGoal delegate) {
            super(vampire, false);
            this.vampire = vampire;
            this.delegate = delegate;
        }

        @Override
        public boolean canUse() {
            return !this.vampire.isAllied() && this.delegate.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !this.vampire.isAllied() && this.delegate.canContinueToUse();
        }

        @Override
        public void start() {
            this.delegate.start();
        }

        @Override
        public void stop() {
            this.delegate.stop();
        }

        @Override
        public void tick() {
            this.delegate.tick();
        }
    }

    /** 友方契约目标：契约玩家攻击过的敌人会被标记并追击 */
    private class AlliedMarkTargetGoal extends Goal {
        AlliedMarkTargetGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (!isAllied()) return false;
            LivingEntity enemy = this.validMarkedEnemy();
            if (enemy == null) return false;
            AdvancedVampireEntity.this.setTarget(enemy);
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return isAllied() && this.validMarkedEnemy() != null;
        }

        @Override
        public void stop() {
            AdvancedVampireEntity.this.setTarget(null);
        }

        private LivingEntity validMarkedEnemy() {
            LivingEntity enemy = AdvancedVampireEntity.this.markedEnemy;
            if (enemy == null || !enemy.isAlive() || AdvancedVampireEntity.this.markTimer <= 0
                || AdvancedVampireEntity.this.isBoundPlayer(enemy)
                || enemy.level() != AdvancedVampireEntity.this.level()) {
                return null;
            }
            double range = AdvancedVampireEntity.this.getAttributeValue(Attributes.FOLLOW_RANGE);
            return AdvancedVampireEntity.this.distanceToSqr(enemy) <= range * range ? enemy : null;
        }
    }

    /** 契约跟随：以高于闲逛的优先级紧跟契约玩家，追击敌人时自动让位 */
    private class FollowBoundPlayerGoal extends Goal {
        private int repathDelay = 0;

        FollowBoundPlayerGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!isAllied()) return false;
            Player owner = AdvancedVampireEntity.this.getBoundPlayer();
            return owner != null && owner.isAlive()
                && owner.level() == AdvancedVampireEntity.this.level()
                && AdvancedVampireEntity.this.distanceToSqr(owner) > FOLLOW_START_DIST_SQ;
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public void start() {
            this.repathDelay = 0;
        }

        @Override
        public void stop() {
            AdvancedVampireEntity.this.getNavigation().stop();
        }

        @Override
        public void tick() {
            Player owner = AdvancedVampireEntity.this.getBoundPlayer();
            if (owner == null) return;
            AdvancedVampireEntity.this.getLookControl().setLookAt(owner, 30.0F, 30.0F);
            if (--this.repathDelay <= 0) {
                AdvancedVampireEntity.this.getNavigation().moveTo(owner, FOLLOW_SPEED);
                this.repathDelay = 10;
            }
        }
    }

    /** 是否已通过银十字架与某玩家缔结契约 */
    public boolean isAllied() {
        return this.boundPlayerUUID != null;
    }

    /** 是否与该玩家缔结契约 */
    public boolean isBoundTo(Player player) {
        return this.boundPlayerUUID != null && this.boundPlayerUUID.equals(player.getUUID());
    }

    /** 是否为该实体的契约玩家或 /stop 标记的友方玩家（友方免伤判定） */
    public boolean isBoundPlayer(Entity entity) {
        return (this.boundPlayerUUID != null && this.boundPlayerUUID.equals(entity.getUUID()))
            || this.friendlyPlayers.contains(entity.getUUID());
    }

    public UUID getBoundPlayerUUID() {
        return this.boundPlayerUUID;
    }

    /** /stop 指令标记的友方玩家名单 */
    public Set<UUID> getFriendlyPlayers() {
        return this.friendlyPlayers;
    }

    /** 把一名玩家加入本吸血鬼的友方名单 */
    public void addFriendlyPlayer(UUID playerUUID) {
        this.friendlyPlayers.add(playerUUID);
        if (this.getTarget() != null && this.isBoundPlayer(this.getTarget())) {
            this.setTarget(null);
        }
    }

    /** 清空 /stop 友方名单 */
    public void clearFriendlyPlayers() {
        this.friendlyPlayers.clear();
    }

    /** 是否匹配 /stop 指令中的高级吸血鬼称呼：未命名用 advanced vampire，命名后用自定义名 */
    public boolean matchesStopName(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return false;
        if (this.hasCustomName()
            && this.getCustomName().getString().trim().toLowerCase(Locale.ROOT).equals(q)) {
            return true;
        }
        boolean defaultAlias = q.equals("advanced vampire") || q.equals("advanced_vampire")
            || q.equals("end_reverie:advanced_vampire") || q.equals("高级吸血鬼");
        return defaultAlias && !this.hasCustomName();
    }

    /** 缔结契约：停止敌对、清空当前目标，转为契约玩家的友方单位 */
    public void bindToPlayer(Player player) {
        this.boundPlayerUUID = player.getUUID();
        this.boundContractGeneration = VampireAllegiance.getContractGeneration(player);
        this.friendlyPlayers.clear();
        this.setTarget(null);
        this.markedEnemy = null;
        this.markTimer = 0;
        this.chargeTicks = 0;
        this.chargeTarget = null;
        this.getNavigation().stop();
    }

    /** 契约者死亡后回归野生：解除契约、清空 /stop 友方名单与追击目标，并解绑其友方召唤物 */
    public void unbindPlayer() {
        UUID owner = this.boundPlayerUUID;
        if (owner == null) return;
        this.boundPlayerUUID = null;
        this.boundContractGeneration = -1;
        this.friendlyPlayers.clear();
        this.setTarget(null);
        this.markedEnemy = null;
        this.markTimer = 0;
        this.chargeTicks = 0;
        this.chargeTarget = null;
        this.getNavigation().stop();
        if (this.level() instanceof ServerLevel level) {
            VampireAllegiance.releaseMinions(level, owner);
        }
    }

    /** 契约玩家攻击了某敌人（或契约者受到该敌人伤害）：立刻标记并追击，记忆 30 秒 */
    public void markEnemy(LivingEntity enemy) {
        if (!this.isAllied() || enemy == null || !enemy.isAlive() || this.isBoundPlayer(enemy)) return;
        this.markedEnemy = enemy;
        this.markTimer = MARK_DURATION;
        this.setTarget(enemy);
    }

    /** 是否正在蓄力魔法球（渲染器据此显示抬手与粒子） */
    public boolean isCharging() {
        return this.chargeTicks > 0;
    }

    /** 蓄力进度 0→1（渲染器用） */
    public float getChargeProgress(float partialTick) {
        if (this.chargeTicks <= 0) return 0.0F;
        return 1.0F - (this.chargeTicks - partialTick) / (float) CHARGE_TICKS;
    }

    /** 该批召唤物是否仍有存活者（同时清理已死亡/已卸载的 UUID） */
    private boolean hasLivingSummons(List<UUID> summonIds) {
        summonIds.removeIf(uuid -> {
            Entity minion = this.level().getEntity(uuid);
            return minion == null || !minion.isAlive() || minion.isRemoved();
        });
        return !summonIds.isEmpty();
    }

    /** 获取在线的契约玩家（仅服务端） */
    public Player getBoundPlayer() {
        if (this.boundPlayerUUID == null || !(this.level() instanceof ServerLevel server)) return null;
        return server.getServer().getPlayerList().getPlayer(this.boundPlayerUUID);
    }

    /** 从契约玩家吸取生命值并回复自身；不会把玩家吸到 2 点以下，返回实际回复量 */
    public float drainHealthFromPlayer(Player player, float amount) {
        if (!this.isBoundTo(player) || !this.isAlive() || !player.isAlive()) return 0.0F;
        float maxHeal = this.getMaxHealth() - this.getHealth();
        float available = player.getHealth() - MIN_PLAYER_HEALTH;
        float actual = Math.min(Math.min(amount, maxHeal), available);
        if (actual <= 0.0F) return 0.0F;
        player.setHealth(player.getHealth() - actual);
        this.heal(actual);
        this.spawnDrainParticles(player);
        return actual;
    }

    /** 接受治疗药水回复生命值，返回实际回复量 */
    public float healFromPotion(float amount) {
        if (!this.isAlive()) return 0.0F;
        float before = this.getHealth();
        this.heal(amount);
        float healed = this.getHealth() - before;
        if (healed > 0.0F) {
            for (int i = 0; i < 8; i++) {
                this.level().addParticle(ParticleTypes.HEART,
                    this.getX() + (this.random.nextDouble() - 0.5D) * 0.8D,
                    this.getY() + 0.8D + this.random.nextDouble() * 1.0D,
                    this.getZ() + (this.random.nextDouble() - 0.5D) * 0.8D,
                    0.0D, 0.02D, 0.0D);
            }
        }
        return healed;
    }

    /** 契约玩家→吸血鬼的红色吸血粒子与音效 */
    private void spawnDrainParticles(Player player) {
        if (!(this.level() instanceof ServerLevel server)) return;
        Vec3 from = player.getEyePosition().subtract(0.0D, 0.3D, 0.0D);
        Vec3 to = this.getEyePosition().subtract(0.0D, 0.3D, 0.0D);
        for (int i = 0; i < 8; i++) {
            double t = i / 7.0D;
            server.sendParticles(DRAIN_PARTICLE,
                Mth.lerp(t, from.x, to.x), Mth.lerp(t, from.y, to.y), Mth.lerp(t, from.z, to.z),
                1, 0.05D, 0.05D, 0.05D, 0.0D);
        }
        server.playSound(null, this.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
            SoundSource.HOSTILE, 0.6F, 0.7F);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        ValueOutput.TypedOutputList<UUID> vampires = output.list("LastVampireSummon", UUIDUtil.STRING_CODEC);
        for (UUID uuid : this.lastVampireSummon) vampires.add(uuid);
        ValueOutput.TypedOutputList<UUID> bats = output.list("LastBatSummon", UUIDUtil.STRING_CODEC);
        for (UUID uuid : this.lastBatSummon) bats.add(uuid);
        if (this.boundPlayerUUID != null) {
            output.putString("BoundPlayer", this.boundPlayerUUID.toString());
            output.putInt("BoundContractGeneration", this.boundContractGeneration);
        }
        VampireAllegiance.saveFriendlyPlayers(output, this.friendlyPlayers);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.lastVampireSummon.clear();
        input.listOrEmpty("LastVampireSummon", UUIDUtil.STRING_CODEC)
            .forEach(this.lastVampireSummon::add);
        this.lastBatSummon.clear();
        input.listOrEmpty("LastBatSummon", UUIDUtil.STRING_CODEC)
            .forEach(this.lastBatSummon::add);
        this.boundPlayerUUID = input.getString("BoundPlayer")
            .map(UUID::fromString).orElse(null);
        this.boundContractGeneration = input.getInt("BoundContractGeneration").orElse(-1);
        VampireAllegiance.readFriendlyPlayers(input, this.friendlyPlayers);
        this.markedEnemy = null;
        this.markTimer = 0;
    }

    /** 每 tick 推进蓄力、递减冷却，并处理友方契约的标记衰减与被动吸血回血 */
    @Override
    public void tick() {
        super.tick();
        for (int i = 0; i < this.cooldowns.length; i++) {
            if (this.cooldowns[i] > 0) this.cooldowns[i]--;
        }
        if (this.markTimer > 0) this.markTimer--;
        if (this.drainCooldown > 0) this.drainCooldown--;
        // 契约者死亡过（代次变化）：即使吸血鬼此前在未加载区块，加载后也自动回归野生
        if (!this.level().isClientSide() && this.boundPlayerUUID != null
            && this.boundContractGeneration >= 0) {
            Player owner = this.getBoundPlayer();
            if (owner != null
                && VampireAllegiance.getContractGeneration(owner) != this.boundContractGeneration) {
                this.unbindPlayer();
            }
        }
        // 契约者距离过远（或进入其他维度）时，把契约吸血鬼刷新到契约者附近
        if (!this.level().isClientSide() && this.isAllied()) {
            Player owner = this.getBoundPlayer();
            if (owner != null && owner.isAlive()
                && (owner.level() != this.level() || this.distanceToSqr(owner) > TELEPORT_DIST_SQ)) {
                this.teleportNearOwner(owner);
            }
        }
        if (!this.level().isClientSide() && this.isAllied()
            && this.drainCooldown <= 0 && this.getHealth() < this.getMaxHealth() * 0.5F) {
            Player owner = this.getBoundPlayer();
            if (owner != null && owner.isAlive() && owner.distanceToSqr(this) <= 256.0D) {
                this.drainHealthFromPlayer(owner, PASSIVE_DRAIN_HP);
                this.drainCooldown = PASSIVE_DRAIN_INTERVAL;
            }
        }
        if (this.chargeTicks > 0) {
            this.chargeTicks--;
            if (this.level().isClientSide()) {
                Vec3 hand = this.getHandParticlePos();
                for (int i = 0; i < 2; i++) {
                    this.level().addParticle(ParticleTypes.PORTAL,
                        hand.x + (this.random.nextDouble() - 0.5D) * 0.3D,
                        hand.y + (this.random.nextDouble() - 0.5D) * 0.3D,
                        hand.z + (this.random.nextDouble() - 0.5D) * 0.3D,
                        0.0D, 0.02D, 0.0D);
                }
            }
            if (this.chargeTicks == 0 && this.chargeTarget != null) {
                if (!this.level().isClientSide()) {
                    this.fireMagicOrb(this.chargeTarget);
                }
                this.chargeTarget = null;
            }
        }
    }

    /** 主手位置（用于蓄力粒子） */
    private Vec3 getHandParticlePos() {
        float yaw = this.getYRot() * ((float) Math.PI / 180.0F);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);
        return new Vec3(
            this.getX() + rightX * 0.45D + forwardX * 0.40D,
            this.getY() + 1.15D,
            this.getZ() + rightZ * 0.45D + forwardZ * 0.40D);
    }

    /** 把契约吸血鬼刷新到契约者附近的安全落脚点（支持跨维度） */
    private void teleportNearOwner(Player owner) {
        if (!(owner.level() instanceof ServerLevel targetLevel)) return;
        Vec3 dest = this.findSafeTeleportPos(targetLevel, owner);
        if (dest == null) return;
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        if (targetLevel == this.level()) {
            this.teleportTo(dest.x, dest.y, dest.z);
        } else {
            this.teleport(new TeleportTransition(targetLevel, dest, Vec3.ZERO,
                owner.getYRot(), owner.getXRot(), TeleportTransition.DO_NOTHING));
        }
    }

    /** 在契约者周围寻找可站立且不与方块重叠的落脚点 */
    private Vec3 findSafeTeleportPos(ServerLevel level, Player owner) {
        BlockPos origin = owner.blockPosition();
        AABB body = this.getBoundingBox();
        int[][] offsets = new int[][] {
            {2, 0}, {-2, 0}, {0, 2}, {0, -2},
            {2, 2}, {2, -2}, {-2, 2}, {-2, -2},
            {3, 0}, {0, 3}, {-3, 0}, {0, -3},
            {0, 0}
        };
        for (int[] offset : offsets) {
            int bx = origin.getX() + offset[0];
            int bz = origin.getZ() + offset[1];
            for (int by = origin.getY() + 2; by >= origin.getY() - 3; by--) {
                BlockPos floor = new BlockPos(bx, by, bz);
                if (!level.getBlockState(floor).isSolid()) continue;
                double x = bx + 0.5D;
                double y = by + 1.0D;
                double z = bz + 0.5D;
                AABB candidate = body.move(x - this.getX(), y - this.getY(), z - this.getZ());
                if (level.noCollision(candidate)) {
                    return new Vec3(x, y, z);
                }
            }
        }
        return null;
    }

    /** 命中玩家/村民时吸血 0.25；受「抑制吸血」停止 */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (this.isBoundPlayer(target)) return false;
        boolean dealt = super.doHurtTarget(level, target);
        if (dealt) {
            this.tryLifesteal(target);
        }
        return dealt;
    }

    private void tryLifesteal(Entity target) {
        if (this.isBoundPlayer(target)) return;
        if ((target instanceof Player || target instanceof Villager)
            && !this.hasEffect(VampireEffects.SUPPRESS_LIFESTEAL.getHolder().orElseThrow())) {
            this.heal(0.25F);
        }
    }

    /** 蓄力完成后发射魔法球（外部类方法，供 tick 与攻击目标共用） */
    private void fireMagicOrb(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel server) || target == null || !target.isAlive()) return;
        Vec3 hand = this.getHandParticlePos();
        MagicOrbEntity orb = new MagicOrbEntity(
            EndReverie.MAGIC_ORB_ENTITY.get(), server);
        orb.setPos(hand.x, hand.y, hand.z);
        orb.setOwner(this);
        orb.setItem(new ItemStack(EndReverie.MAGIC_ORB.get()));
        Vec3 dir = target.getEyePosition().subtract(hand).normalize();
        orb.shoot(dir.x, dir.y, dir.z, 1.6F, 0.0F);
        server.addFreshEntity(orb);
        server.playSound(null, this.blockPosition(),
            SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 1.0F, 0.9F);
    }

    @Override
    protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource damageSource) {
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

    /** 随机五选一攻击目标（EnumSet MOVE/LOOK） */
    private class AdvancedVampireAttackGoal extends Goal {
        private int globalCooldown = 0;

        AdvancedVampireAttackGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = AdvancedVampireEntity.this.getTarget();
            return target != null && target.isAlive()
                && !AdvancedVampireEntity.this.isBoundPlayer(target);
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public void start() {
            this.globalCooldown = 0;
        }

        @Override
        public void stop() {
            AdvancedVampireEntity.this.getNavigation().stop();
            AdvancedVampireEntity.this.chargeTicks = 0;
            AdvancedVampireEntity.this.chargeTarget = null;
        }

        @Override
        public void tick() {
            LivingEntity target = AdvancedVampireEntity.this.getTarget();
            if (target == null) return;

            AdvancedVampireEntity.this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (this.globalCooldown > 0) this.globalCooldown--;
            // 蓄力中停止移动，专心蓄力
            if (AdvancedVampireEntity.this.chargeTicks > 0) return;

            double distSq = AdvancedVampireEntity.this.distanceToSqr(target);
            // 超出近战范围时向目标靠近
            if (distSq > 16.0D) {
                AdvancedVampireEntity.this.getNavigation().moveTo(target, 1.0D);
            } else {
                AdvancedVampireEntity.this.getNavigation().stop();
            }
            if (this.globalCooldown > 0) return;

            // 收集当前冷却就绪的招式：两式召唤需等各自上一批召唤物全部死亡；第五式需贴近 3 格内，随机选一
            List<Integer> available = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                if (AdvancedVampireEntity.this.cooldowns[i] > 0) continue;
                if (i == 0 && AdvancedVampireEntity.this.hasLivingSummons(AdvancedVampireEntity.this.lastVampireSummon)) continue;
                if (i == 1 && AdvancedVampireEntity.this.hasLivingSummons(AdvancedVampireEntity.this.lastBatSummon)) continue;
                available.add(i);
            }
            if (distSq <= STAFF_REACH_SQ && AdvancedVampireEntity.this.cooldowns[4] <= 0) {
                available.add(4);
            }
            if (available.isEmpty()) return;

            int choice = available.get(AdvancedVampireEntity.this.random.nextInt(available.size()));
            this.globalCooldown = GLOBAL_ATTACK_INTERVAL;
            AdvancedVampireEntity.this.cooldowns[choice] = switch (choice) {
                case 0 -> CD_SUMMON_VAMPIRES;
                case 1 -> CD_SUMMON_BATS;
                case 2 -> CD_MAGIC_ORB;
                case 3 -> CD_SPIKES;
                default -> GLOBAL_ATTACK_INTERVAL;
            };

            switch (choice) {
                case 0 -> summonVampires();
                case 1 -> summonBloodthirstyBats();
                case 2 -> beginCharge(target);
                case 3 -> summonSpikes(target);
                case 4 -> swingStaff(target);
            }
        }

        /** 第一式：召唤 5 只下级吸血鬼 */
        private void summonVampires() {
            if (!(AdvancedVampireEntity.this.level() instanceof ServerLevel server)) return;
            AdvancedVampireEntity.this.swing(InteractionHand.MAIN_HAND);
            AdvancedVampireEntity.this.lastVampireSummon.clear();
            for (int i = 0; i < 5; i++) {
                double angle = (Math.PI * 2.0D * i) / 5.0D + AdvancedVampireEntity.this.random.nextDouble() * 0.5D;
                double dist = 2.0D + AdvancedVampireEntity.this.random.nextDouble() * 1.5D;
                double x = AdvancedVampireEntity.this.getX() + Math.cos(angle) * dist;
                double z = AdvancedVampireEntity.this.getZ() + Math.sin(angle) * dist;
                double y = AdvancedVampireEntity.this.getY();
                LowerVampireEntity minion = new LowerVampireEntity(EndReverie.LOWER_VAMPIRE.get(), server);
                minion.setPos(x, y, z);
                minion.setYRot((float) (angle * 180.0D / Math.PI));
                minion.setAlignedPlayer(AdvancedVampireEntity.this.boundPlayerUUID);
                minion.setFriendlyPlayers(AdvancedVampireEntity.this.friendlyPlayers);
                minion.getPersistentData().putBoolean(LowerVampirePopulation.SUMMONED_TAG, true);
                minion.setTarget(AdvancedVampireEntity.this.getTarget());
                server.addFreshEntity(minion);
                AdvancedVampireEntity.this.lastVampireSummon.add(minion.getUUID());
            }
            server.playSound(null, AdvancedVampireEntity.this.blockPosition(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.8F);
        }

        /** 第二式：召唤 7 只喋血蝙蝠 + 附近 20×20×20 格玩家失明 */
        private void summonBloodthirstyBats() {
            if (!(AdvancedVampireEntity.this.level() instanceof ServerLevel server)) return;
            AdvancedVampireEntity.this.swing(InteractionHand.OFF_HAND);
            AdvancedVampireEntity.this.lastBatSummon.clear();
            for (int i = 0; i < 7; i++) {
                double angle = (Math.PI * 2.0D * i) / 7.0D + AdvancedVampireEntity.this.random.nextDouble() * 0.4D;
                double dist = 1.5D + AdvancedVampireEntity.this.random.nextDouble() * 1.5D;
                BloodthirstyBatEntity bat = new BloodthirstyBatEntity(EndReverie.BLOODTHIRSTY_BAT.get(), server);
                bat.setPos(
                    AdvancedVampireEntity.this.getX() + Math.cos(angle) * dist,
                    AdvancedVampireEntity.this.getY() + 1.0D + AdvancedVampireEntity.this.random.nextDouble(),
                    AdvancedVampireEntity.this.getZ() + Math.sin(angle) * dist);
                bat.setAlignedPlayer(AdvancedVampireEntity.this.boundPlayerUUID);
                bat.setFriendlyPlayers(AdvancedVampireEntity.this.friendlyPlayers);
                bat.setTarget(AdvancedVampireEntity.this.getTarget());
                server.addFreshEntity(bat);
                AdvancedVampireEntity.this.lastBatSummon.add(bat.getUUID());
            }
            // 20×20×20 格（以自身为中心，各轴 ±10 格）内玩家施加失明；契约玩家豁免
            for (Player player : server.getPlayers(p ->
                !AdvancedVampireEntity.this.isBoundPlayer(p)
                    && Math.abs(p.getX() - AdvancedVampireEntity.this.getX()) <= 10.0D
                    && Math.abs(p.getY() - AdvancedVampireEntity.this.getY()) <= 10.0D
                    && Math.abs(p.getZ() - AdvancedVampireEntity.this.getZ()) <= 10.0D)) {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS_TICKS));
            }
            server.playSound(null, AdvancedVampireEntity.this.blockPosition(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.7F);
        }

        /** 第三式起手：开始蓄力（参考弩装填） */
        private void beginCharge(LivingEntity target) {
            AdvancedVampireEntity.this.chargeTicks = CHARGE_TICKS;
            AdvancedVampireEntity.this.chargeTarget = target;
            AdvancedVampireEntity.this.swing(InteractionHand.MAIN_HAND);
            AdvancedVampireEntity.this.level().playSound(null, AdvancedVampireEntity.this.blockPosition(),
                SoundEvents.CROSSBOW_LOADING_START.value(), SoundSource.HOSTILE, 1.0F, 1.0F);
        }

        /** 第四式：在目标处召唤唤魔者式红色地刺（一排 4 根） */
        private void summonSpikes(LivingEntity target) {
            if (!(AdvancedVampireEntity.this.level() instanceof ServerLevel server)) return;
            AdvancedVampireEntity.this.swing(InteractionHand.MAIN_HAND);
            double dx = target.getX() - AdvancedVampireEntity.this.getX();
            double dz = target.getZ() - AdvancedVampireEntity.this.getZ();
            float yaw = (float) Mth.atan2(dx, dz);
            // 沿施法者→目标方向排布 4 根地刺
            for (int i = 0; i < 4; i++) {
                double offset = (i - 1.5D) * 1.2D;
                double sideX = Math.cos(yaw) * offset;
                double sideZ = -Math.sin(yaw) * offset;
                BloodSpikeEntity spike = new BloodSpikeEntity(
                    server,
                    target.getX() + sideX, target.getY(), target.getZ() + sideZ,
                    yaw, 10 + i * 4, AdvancedVampireEntity.this);
                server.addFreshEntity(spike);
            }
            server.playSound(null, AdvancedVampireEntity.this.blockPosition(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.9F);
        }

        /** 第五式：靠近目标快速挥击手杖，15 点伤害（单独结算，不走基础 14 攻） */
        private void swingStaff(LivingEntity target) {
            if (AdvancedVampireEntity.this.isBoundPlayer(target)) return;
            AdvancedVampireEntity.this.swing(InteractionHand.MAIN_HAND);
            if (AdvancedVampireEntity.this.level() instanceof ServerLevel server) {
                target.hurt(server.damageSources().mobAttack(AdvancedVampireEntity.this), 15.0F);
                AdvancedVampireEntity.this.tryLifesteal(target);
            }
        }
    }
}
