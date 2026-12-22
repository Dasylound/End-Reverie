package io.github.dasylound.end_reverie;

import net.minecraft.core.UUIDUtil;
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
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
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

    private final int[] cooldowns = new int[5];
    /** 最近一次召唤出的下级吸血鬼 UUID：该批未全部死亡前不能再放第一式 */
    private final List<UUID> lastVampireSummon = new ArrayList<>();
    /** 最近一次召唤出的喋血蝙蝠 UUID：该批未全部死亡前不能再放第二式 */
    private final List<UUID> lastBatSummon = new ArrayList<>();
    /** 蓄力剩余 tick，>0 表示正在蓄力（第三式） */
    private int chargeTicks = 0;
    /** 蓄力结束瞬间待发射的目标 */
    private LivingEntity chargeTarget;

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
        this.goalSelector.addGoal(2, new RandomStrollGoal(this, 0.8D));
        // 最高仇恨：狼人（优先级 0，范围内有狼人时其他目标选择器全部让位）
        this.targetSelector.addGoal(0, new NearestAttackableTargetGoal<>(this, WerewolfEntity.class, 10, false, false, null));
        this.targetSelector.addGoal(1, new SilverAwareTargetGoal<>(this, Player.class, true, true));
        this.targetSelector.addGoal(2, new SilverAwareTargetGoal<>(this, Villager.class, true, true));
        this.targetSelector.addGoal(3, new SilverAwareTargetGoal<>(this, IronGolem.class, true, true));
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

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        ValueOutput.TypedOutputList<UUID> vampires = output.list("LastVampireSummon", UUIDUtil.STRING_CODEC);
        for (UUID uuid : this.lastVampireSummon) vampires.add(uuid);
        ValueOutput.TypedOutputList<UUID> bats = output.list("LastBatSummon", UUIDUtil.STRING_CODEC);
        for (UUID uuid : this.lastBatSummon) bats.add(uuid);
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
    }

    /** 每 tick 推进蓄力并递减各招式冷却 */
    @Override
    public void tick() {
        super.tick();
        for (int i = 0; i < this.cooldowns.length; i++) {
            if (this.cooldowns[i] > 0) this.cooldowns[i]--;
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

    /** 命中玩家/村民时吸血 0.25；受「抑制吸血」停止 */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean dealt = super.doHurtTarget(level, target);
        if (dealt) {
            this.tryLifesteal(target);
        }
        return dealt;
    }

    private void tryLifesteal(Entity target) {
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
            return target != null && target.isAlive();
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
                bat.setTarget(AdvancedVampireEntity.this.getTarget());
                server.addFreshEntity(bat);
                AdvancedVampireEntity.this.lastBatSummon.add(bat.getUUID());
            }
            // 20×20×20 格（以自身为中心，各轴 ±10 格）内玩家施加失明
            for (Player player : server.getPlayers(p ->
                Math.abs(p.getX() - AdvancedVampireEntity.this.getX()) <= 10.0D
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
            AdvancedVampireEntity.this.swing(InteractionHand.MAIN_HAND);
            if (AdvancedVampireEntity.this.level() instanceof ServerLevel server) {
                target.hurt(server.damageSources().mobAttack(AdvancedVampireEntity.this), 15.0F);
                AdvancedVampireEntity.this.tryLifesteal(target);
            }
        }
    }
}
