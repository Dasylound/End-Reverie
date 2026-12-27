package io.github.dasylound.end_reverie;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * 末影精灵：小型末影生物，生命值 30、速度 1、护甲 0、击退抗性 0。
 *
 * <p>行为：
 * <ul>
 *   <li><b>天生亲和末影人</b>：不会受到末影人的任何伤害；玩家攻击它时，附近 16 格内的末影人会立刻
 *       被激怒并反击该玩家；没有玩家威胁时会主动飘到附近的末影人身边。</li>
 *   <li><b>害怕玩家</b>：任意非旁观玩家（包括创造模式）靠近 10 格内就立刻掉头逃跑。</li>
 *   <li><b>可用玻璃瓶捕捉</b>：手持玻璃瓶右键它，会变成「瓶装末影精灵」物品
 *       （{@link BottledEnderSpriteItem} 可再放出来）。</li>
 * </ul>
 */
public class EnderSpriteEntity extends PathfinderMob {

    /** 玩家靠近到多少格开始逃跑 */
    private static final float FLEE_DISTANCE = 10.0F;
    /** 玻璃瓶捕捉范围（格）：比原版 3 格交互距离放大一倍，服务端按自身实际位置判定 */
    public static final double CATCH_RADIUS = 6.0D;
    /** 被玩家攻击时，护短末影人的搜索半径 */
    private static final double ENDERMAN_PROTECT_RADIUS = 16.0D;
    /** 空闲时亲近末影人的搜索半径 */
    private static final double ENDERMAN_FOLLOW_RADIUS = 12.0D;

    public EnderSpriteEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 30.0D)
            .add(Attributes.MOVEMENT_SPEED, 1.0D)
            .add(Attributes.ARMOR, 0.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.0D);
    }

    /** 自然生成规则：只在末地维度自然生成（末地各群系）；刷怪蛋 / 瓶装放出等非自然途径不受限 */
    public static boolean checkEnderSpriteSpawnRules(EntityType<EnderSpriteEntity> type,
                                                     ServerLevelAccessor level,
                                                     EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (reason == EntitySpawnReason.NATURAL) {
            return level.getLevel().dimension() == Level.END;
        }
        return true;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // 害怕玩家：任何非旁观玩家（含创造模式）靠近就逃；
        // 潜行靠近（玩家蹲下）不会惊动它，方便用玻璃瓶捕捉
        this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Player.class, FLEE_DISTANCE, 1.0D, 1.0D,
            e -> e instanceof Player p && !p.isSpectator() && !p.isShiftKeyDown()));
        // 亲和末影人：没有玩家威胁时主动靠近附近的末影人
        this.goalSelector.addGoal(2, new FollowEndermanGoal());
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    // ==================== 亲和末影人：免疫其伤害 + 末影人护短 + 空闲时靠近 ====================

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // 末影人不会伤害末影精灵
        if (source.getEntity() instanceof EnderMan) {
            return false;
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && source.getEntity() instanceof Player attacker && !attacker.isSpectator()) {
            this.callEndermenToDefend(level, attacker);
        }
        return hurt;
    }

    /** 玩家打了末影精灵：16 格内的末影人立刻把该玩家当作愤怒目标反击 */
    private void callEndermenToDefend(ServerLevel level, Player attacker) {
        for (EnderMan enderman : level.getEntitiesOfClass(EnderMan.class,
                this.getBoundingBox().inflate(ENDERMAN_PROTECT_RADIUS, 8.0D, ENDERMAN_PROTECT_RADIUS))) {
            LivingEntity current = enderman.getTarget();
            if (current != null && current.isAlive() && current != attacker) {
                continue;
            }
            enderman.setPersistentAngerTarget(EntityReference.<LivingEntity>of(attacker));
            enderman.startPersistentAngerTimer();
            enderman.setTarget(attacker);
        }
    }

    /** 末影精灵不会摔伤 */
    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    /** 空闲时飘到最近的末影人身边（3 格内停下，末影人走远了再跟上） */
    private final class FollowEndermanGoal extends Goal {
        private EnderMan target;
        private int scanCooldown;

        private FollowEndermanGoal() {
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (this.scanCooldown > 0) {
                this.scanCooldown--;
                return false;
            }
            this.target = this.findNearbyEnderman();
            if (this.target == null) {
                this.scanCooldown = 40;
                return false;
            }
            if (this.target.distanceToSqr(EnderSpriteEntity.this) <= 9.0D) {
                this.scanCooldown = 20;
                return false;
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.target == null || !this.target.isAlive()) {
                return false;
            }
            double d = this.target.distanceToSqr(EnderSpriteEntity.this);
            return d > 4.0D && d < (ENDERMAN_FOLLOW_RADIUS + 4.0D) * (ENDERMAN_FOLLOW_RADIUS + 4.0D);
        }

        @Override
        public void start() {
            if (this.target != null) {
                EnderSpriteEntity.this.getNavigation().moveTo(this.target, 1.0D);
            }
        }

        @Override
        public void tick() {
            if (EnderSpriteEntity.this.tickCount % 10 == 0 && this.target != null && this.target.isAlive()) {
                EnderSpriteEntity.this.getNavigation().moveTo(this.target, 1.0D);
            }
        }

        @Override
        public void stop() {
            this.target = null;
            this.scanCooldown = 30;
            EnderSpriteEntity.this.getNavigation().stop();
        }

        private EnderMan findNearbyEnderman() {
            EnderMan nearest = null;
            double best = Double.MAX_VALUE;
            for (EnderMan enderman : EnderSpriteEntity.this.level().getEntitiesOfClass(EnderMan.class,
                    EnderSpriteEntity.this.getBoundingBox().inflate(ENDERMAN_FOLLOW_RADIUS))) {
                double d = enderman.distanceToSqr(EnderSpriteEntity.this);
                if (d < best) {
                    best = d;
                    nearest = enderman;
                }
            }
            return nearest;
        }
    }

    // ==================== 玻璃瓶捕捉 ====================

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(Items.GLASS_BOTTLE)) {
            return super.mobInteract(player, hand);
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            catchWithBottle(serverLevel, player, this, hand);
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * 服务端：由客户端捕捉包触发的兜底捕捉（见 {@link EnderSpriteCatchNetwork}）。
     * <ul>
     *   <li>targetId >= 0：客户端射线选中的实体，校验它确实是本模组的末影精灵且服务端实际距离在捕捉半径内；</li>
     *   <li>targetId < 0：客户端右键未命中实体（例如隔着较远距离或延迟错位），在捕捉半径内就近找一只。</li>
     * </ul>
     */
    public static void tryCatchFromPacket(ServerPlayer player, int targetId) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (player.isSpectator()) return;
        if (!player.getMainHandItem().is(Items.GLASS_BOTTLE)) return;

        EnderSpriteEntity target = null;
        if (targetId >= 0) {
            Entity entity = level.getEntity(targetId);
            if (entity instanceof EnderSpriteEntity sprite && sprite.isAlive() && !sprite.isRemoved()
                    && player.distanceToSqr(sprite) <= CATCH_RADIUS * CATCH_RADIUS) {
                target = sprite;
            }
        } else {
            // 正在对着水/水源方块右键（原版装水）时不抢交互
            if (isAimingAtWater(player)) return;
            double best = CATCH_RADIUS * CATCH_RADIUS;
            for (EnderSpriteEntity sprite : level.getEntitiesOfClass(EnderSpriteEntity.class,
                    player.getBoundingBox().inflate(CATCH_RADIUS))) {
                if (!sprite.isAlive() || sprite.isRemoved()) continue;
                double d = sprite.distanceToSqr(player);
                if (d <= best) {
                    best = d;
                    target = sprite;
                }
            }
        }
        if (target == null) return;
        catchWithBottle(level, player, target, InteractionHand.MAIN_HAND);
    }

    /** 玩家视线前方是否正对着水源（原版玻璃瓶装水判定） */
    private static boolean isAimingAtWater(Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        BlockHitResult hit = player.level().clip(
            new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        return player.level().getFluidState(hit.getBlockPos()).is(FluidTags.WATER);
    }

    /** 实际捕捉：消耗玻璃瓶（创造不消耗），换成瓶装末影精灵，播声放粒子并移除实体 */
    private static boolean catchWithBottle(ServerLevel level, Player player, EnderSpriteEntity sprite, InteractionHand hand) {
        if (!sprite.isAlive() || sprite.isRemoved()) return false;
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(Items.GLASS_BOTTLE)) return false;
        ItemStack bottled = new ItemStack(EndReverie.BOTTLED_ENDER_SPRITE.get());
        stack.consume(1, player);
        if (!player.getInventory().add(bottled)) {
            player.drop(bottled, false);
        }
        double cy = sprite.getY() + sprite.getBbHeight() * 0.5D;
        level.playSound(null, sprite.getX(), sprite.getY(), sprite.getZ(),
            SoundEvents.BOTTLE_FILL, SoundSource.NEUTRAL, 1.0F, 1.0F);
        level.playSound(null, sprite.getX(), sprite.getY(), sprite.getZ(),
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.5F, 1.6F);
        level.sendParticles(ParticleTypes.PORTAL, sprite.getX(), cy, sprite.getZ(),
            24, 0.25D, sprite.getBbHeight() * 0.35D, 0.25D, 0.6D);
        sprite.discard();
        return true;
    }
}
