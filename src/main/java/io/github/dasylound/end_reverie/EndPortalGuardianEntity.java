package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** 末影守门人：激活末地传送门时现身的四格高 Boss。 */
public class EndPortalGuardianEntity extends Monster {

    private static final String PORTAL_KEY = "GuardianPortalCorner";
    private static final float ATTACK_DAMAGE = 10.0F;
    /** 主动范围跺脚：每 60 tick（3 秒）一次，半径 4.5 格，12 点伤害 + 击飞 + 缴械 */
    private static final int SLAM_INTERVAL_TICKS = 60;
    private static final double SLAM_RADIUS = 4.5D;
    private static final float SLAM_DAMAGE = 12.0F;
    /** 踩地动画时长（tick），与 EndPortalGuardianModel.SLAM_DURATION 一致 */
    public static final int SLAM_DURATION = 14;
    /** 自定义实体事件：客户端播放踩地动画 + 迸出落地粒子 */
    private static final byte SLAM_EVENT = 62;

    /** 服务端跺脚冷却：初始 20 tick，避免刚现身瞬间贴脸秒踩 */
    private int slamCooldown = 20;
    /** 仅客户端：踩地动画剩余 tick，由实体事件触发、tick 递减 */
    private int clientSlamTicks;

    public EndPortalGuardianEntity(EntityType<EndPortalGuardianEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 300.0)
            .add(Attributes.ARMOR, 10.0)
            .add(Attributes.ATTACK_DAMAGE, 10.0)
            .add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.FOLLOW_RANGE, 48.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        // 铁傀儡式近战攻击模组（近战 + 抬手击飞），配基础游荡与仇恨
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0, 0.0F));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    /** 守门人不怕岩浆与火焰：不会着火，也不会被岩浆 / 火焰类伤害烧死 */
    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isOnFire()) {
            this.clearFire();
        }
        if (this.level().isClientSide()) {
            if (this.clientSlamTicks > 0) {
                this.clientSlamTicks--;
            }
            return;
        }
        // 主动范围跺脚不依赖近战命中：卡两格躲近战也能被震出来挨打、掉武器
        if (this.isAlive() && --this.slamCooldown <= 0) {
            if (this.hasPlayerInSlamRange()) {
                this.slam((ServerLevel) this.level());
                this.slamCooldown = SLAM_INTERVAL_TICKS;
            } else {
                this.slamCooldown = 0; // 范围内没人，保持就绪，玩家一靠近立刻跺脚
            }
        }
    }

    /** 跺脚作用范围：以脚底为中心，水平半径 4.5 格、垂直 -1 ~ +4 格 */
    private AABB slamArea() {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        return new AABB(x - SLAM_RADIUS, y - 1.0D, z - SLAM_RADIUS,
            x + SLAM_RADIUS, y + 4.0D, z + SLAM_RADIUS);
    }

    /** 范围内是否有存活玩家（不检查方块遮挡，卡位同样命中） */
    private boolean hasPlayerInSlamRange() {
        for (Player player : this.level().getEntitiesOfClass(Player.class, this.slamArea())) {
            if (player.isAlive()) {
                return true;
            }
        }
        return false;
    }

    /** 供渲染器读取，客户端专用 */
    public int getSlamTicks() {
        return this.clientSlamTicks;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == SLAM_EVENT) {
            this.clientSlamTicks = SLAM_DURATION;
            if (this.level().isClientSide()) {
                this.spawnSlamParticles();
            }
            return;
        }
        super.handleEntityEvent(id);
    }

    /** 摔落式方块粒子：以脚下方块为准，覆盖整个 4.5 格跺脚范围向外迸出 */
    private void spawnSlamParticles() {
        Level level = this.level();
        BlockState ground = level.getBlockState(this.blockPosition().below());
        if (ground.isAir()) {
            ground = Blocks.STONE.defaultBlockState();
        }
        BlockParticleOption option = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        RandomSource random = level.getRandom();
        for (int i = 0; i < 120; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double radius = 0.25D + random.nextDouble() * 4.0D;
            double speed = 0.12D + random.nextDouble() * 0.30D;
            level.addParticle(option,
                this.getX() + Math.cos(angle) * radius,
                this.getY() + 0.05D + random.nextDouble() * 0.20D,
                this.getZ() + Math.sin(angle) * radius,
                Math.cos(angle) * speed,
                0.15D + random.nextDouble() * 0.45D,
                Math.sin(angle) * speed);
        }
    }

    /** 铁傀儡 doHurtTarget 的节奏：广播攻击事件 → 固定 10 伤害 → 上抛击飞 → 攻击音效 */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        level.broadcastEntityEvent(this, (byte) 4);
        boolean hit = target.hurtServer(level, this.damageSources().mobAttack(this), ATTACK_DAMAGE);
        if (hit) {
            double resist = target instanceof LivingEntity living
                ? living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) : 0.0D;
            double scale = Math.max(0.0D, 1.0D - resist);
            target.setDeltaMovement(target.getDeltaMovement().add(0.0D, 0.4D * scale, 0.0D));
            target.hurtMarked = true;
        }
        this.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 1.0F);
        return hit;
    }

    /**
     * 主动范围跺脚：每 3 秒一次，4.5 格半径内所有玩家 12 点伤害 + 向外击飞 + 主手武器掉地。
     * 不再依赖近战命中次数，也不检查方块遮挡，专门封住「卡两格用近战无伤磨 Boss」。
     */
    private void slam(ServerLevel level) {
        // 迈左腿猛踩的动作 + 落地方块粒子（客户端同步播放）
        level.broadcastEntityEvent(this, SLAM_EVENT);
        for (Player player : level.getEntitiesOfClass(Player.class, this.slamArea())) {
            if (!player.isAlive()) {
                continue;
            }
            player.hurtServer(level, this.damageSources().mobAttack(this), SLAM_DAMAGE);
            double dx = player.getX() - this.getX();
            double dz = player.getZ() - this.getZ();
            double len = Math.max(0.001D, Math.sqrt(dx * dx + dz * dz));
            double resist = player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            double scale = Math.max(0.0D, 1.0D - resist);
            player.setDeltaMovement(dx / len * 0.55D * scale, 0.95D * scale,
                dz / len * 0.55D * scale);
            player.hurtMarked = true;
            disarm(level, player);
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.2F, 0.6F);
    }

    /** 真正把主手武器抛到地上：清空快捷栏选中格 + 带抛掷速度与拾取延迟的掉落物 */
    private void disarm(ServerLevel level, Player player) {
        ItemStack weapon = player.getMainHandItem();
        if (weapon.isEmpty()) {
            return;
        }
        ItemStack dropped = weapon.copy();
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);

        double dx = player.getX() - this.getX();
        double dz = player.getZ() - this.getZ();
        double len = Math.max(0.001D, Math.sqrt(dx * dx + dz * dz));
        ItemEntity item = new ItemEntity(level,
            player.getX(), player.getY() + 0.7D, player.getZ(), dropped);
        item.setDeltaMovement(dx / len * 0.35D, 0.35D, dz / len * 0.35D);
        item.setPickUpDelay(40);
        level.addFreshEntity(item);
    }

    /** 3×3 传送门区域左上角，击败后由 GuardianEvents 用来开门 */
    public void setPortalCorner(BlockPos corner) {
        this.getPersistentData().putLong(PORTAL_KEY, corner.asLong());
    }

    public BlockPos getPortalCorner() {
        CompoundTag data = this.getPersistentData();
        if (!data.contains(PORTAL_KEY)) {
            return null;
        }
        return BlockPos.of(data.getLongOr(PORTAL_KEY, 0L));
    }
}
