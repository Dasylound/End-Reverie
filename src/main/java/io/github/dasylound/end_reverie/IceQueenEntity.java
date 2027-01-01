package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * 冰雪女皇：冰雪城堡主宫殿王座前的中立 NPC。平时可交易；一旦被主动攻击即「激怒」，
 * 使用 5 种攻击方式反击，并且永远不会离开冰雪城堡范围。
 *
 * <p>基础数值：100 生命 / 50 攻击 / 0.4 移速 / 0.3 攻击速度（间隔 66 tick）/ 100 追踪范围 / 12 护甲。
 *
 * <p>五种攻击方式（全部由 {@link IceQueenCombatGoal} 按冷却与距离自动选择）：
 * <ol>
 *   <li>脚下冰锥：在目标脚下预警 12 tick 后爆出冰锥，范围内造成 18 点伤害并附加 5 秒寒冷；</li>
 *   <li>周身冰弹：在身体四周生成 6 枚冰弹齐射（{@link IceBoltEntity}），单发 8 点伤害并附加 5 秒寒冷；</li>
 *   <li>召唤雪傀儡：在周围召唤 3 只雪傀儡（限时 60 秒），它们会自动靠近并朝女皇的目标投掷雪球；</li>
 *   <li>圆形冰刺：以女皇为中心、半径 7 格的圆形范围升起冰刺，造成 18 点伤害并附加 5 秒寒冷；</li>
 *   <li>暴风雪：在自身位置召唤半径 100 格、持续 30 秒的暴风雪（{@link BlizzardRegistry}），
 *       范围内所有可冻结生物每秒被挂上 30 秒「寒冷」（{@link ColdEffect}）。</li>
 * </ol>
 *
 * <p>激怒：被任何生物主动攻击（{@link #hurtServer}）即锁定攻击者并进入激怒状态，期间拒绝交易；
 * 目标死亡或离开 100 格超过 20 秒后恢复平静（清除其召唤的雪傀儡）。
 *
 * <p>城堡限制：由 {@link IceCastlePiece} 生成时会通过 {@link #bindHome} 绑定城堡包围盒；
 * 战斗走位（靠近/后撤）的寻路目标都钳制在包围盒内，若被击退/传送出界则立即拉回王座前的锚点。
 * 刷怪蛋放在城堡外时没有城堡可绑定，此时不限制移动；放进城堡内会自动绑定。
 */
public class IceQueenEntity extends PathfinderMob {

    /** 模组追踪范围 100 格，远高于原版目标选择默认 16 格 */
    private static final double TRACK_RANGE = 100.0D;
    private static final double TRACK_RANGE_SQ = TRACK_RANGE * TRACK_RANGE;
    private static final Identifier CASTLE_STRUCTURE_ID = EndReverie.id("ice_castle");

    /** 女皇召唤的雪傀儡标记（用于目标维护、到期清除与避免误伤） */
    public static final String SUMMON_TAG = "end_reverie_queen_golem";
    private static final String SUMMON_EXPIRE_PREFIX = "end_reverie_queen_golem_expire_";
    /** 雪傀儡存在时长：60 秒 */
    private static final long GOLEM_LIFETIME_TICKS = 1200L;
    private static final int MAX_SUMMONED_GOLEMS = 3;
    /** 目标离开 100 格后的脱战宽限：20 秒 */
    private static final int ANGER_LINGER_TICKS = 400;
    /** 脚下冰锥的预警延迟：12 tick（0.6 秒） */
    private static final int SPIKE_DELAY_TICKS = 12;

    /**
     * 远程交战距离带：目标进入 12~26 格带内时女皇站定施法（冰弹/冰锥/暴风雪/雪傀儡），
     * 更近（&lt;12 格）向后或侧向拉开、更远（&gt;26 格）才靠近，靠近/后撤分别停在约 19 / 17 格处。
     * 只有目标贴到近战距离才抡杖普攻，近身 7 格内仍有圆形冰刺兜底。
     */
    private static final double PREFERRED_MIN_DIST = 12.0D;
    private static final double PREFERRED_MAX_DIST = 26.0D;
    private static final double APPROACH_STOP_DIST = 19.0D;
    private static final double RETREAT_STOP_DIST = 17.0D;

    // 技能冷却（tick）
    private int cdSpike;
    private int cdBolts;
    private int cdGolems;
    private int cdNova;
    private int cdBlizzard;
    /** 两次施法之间的全局间隔，避免所有技能同一 tick 倾泻 */
    private int globalCastCooldown;
    private int meleeCooldown;

    private boolean enraged;
    private int angerTicks;

    /** 城堡包围盒（世界坐标，含最小/最大角）与拉回锚点（王座前出生点） */
    private BlockPos homeMin;
    private BlockPos homeMax;
    private BlockPos homeAnchor;
    private int homeLookupCooldown;

    /** 已预警、尚未爆发的冰锥 */
    private final List<PendingSpike> pendingSpikes = new ArrayList<>();

    private record PendingSpike(double x, double y, double z, long fireTick) {}

    public IceQueenEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    /** 100 血 / 50 攻 / 0.4 移速 / 0.3 攻速 / 100 追踪 / 12 护甲 / 0 击退抗性 */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 100.0D)
            .add(Attributes.ATTACK_DAMAGE, 50.0D)
            .add(Attributes.MOVEMENT_SPEED, 0.4D)
            .add(Attributes.ATTACK_SPEED, 0.3D)
            .add(Attributes.FOLLOW_RANGE, 100.0D)
            .add(Attributes.ARMOR, 12.0D)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // 激怒后的战斗 AI：追击（钳制在城堡内）、近战与五种技能
        this.goalSelector.addGoal(1, new IceQueenCombatGoal(this, 1.0D));
        this.goalSelector.addGoal(2, new RandomStrollGoal(this, 0.6D));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        // 敌意完全由受击/主动锁定驱动（见 hurtServer / setTarget），不使用 HurtByTargetGoal 自动索敌
    }

    /** 不自然消失，保证被带回家的女王不会走远后被清掉 */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    // ==================== 交易与激怒 ====================

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (this.enraged) {
            if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("message.end_reverie.ice_queen.enraged")
                    .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResult.SUCCESS;
        }
        if (!this.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider(
                (containerId, inventory, p) -> new IceQueenTradeMenu(containerId, inventory),
                Component.translatable("container.end_reverie.ice_queen_trade")));
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * 主动攻击女皇（任何生物、任何伤害来源的实体攻击者）都会激怒她：锁定攻击者并进入激怒状态。
     * 她自己的雪傀儡误伤不会触发。
     */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            Entity attacker = source.getEntity();
            if (attacker instanceof LivingEntity living && living != this
                && !living.getTags().contains(SUMMON_TAG)) {
                this.setTarget(living);
                // 玩家（含其射出的弹射物）主动攻击女皇即永久记为「曾激怒冰雪女皇」，雪国胜利之剑不再回应
                if (living instanceof ServerPlayer serverPlayer) {
                    SnowlandVictoryShrineData.get(level).markQueenAngered(serverPlayer.getUUID());
                }
            }
        }
        return hurt;
    }

    @Override
    public void setTarget(LivingEntity target) {
        super.setTarget(target);
        if (target != null && !this.level().isClientSide()) {
            this.enrage();
        }
    }

    public boolean isEnraged() {
        return this.enraged;
    }

    private void enrage() {
        if (!this.enraged) {
            this.enraged = true;
            // 初次激怒时错开五种技能的首次冷却：先冰锥、再冰弹、近身冰刺、召唤雪傀儡，最后暴风雪
            this.cdSpike = 20;
            this.cdBolts = 50;
            this.cdNova = 70;
            this.cdBlizzard = 100;
            this.cdGolems = 120;
            this.globalCastCooldown = 10;
            this.meleeCooldown = 0;
        }
        this.angerTicks = ANGER_LINGER_TICKS;
    }

    private void calmDown(ServerLevel level) {
        if (!this.enraged) {
            return;
        }
        this.enraged = false;
        this.angerTicks = 0;
        super.setTarget(null);
        this.getNavigation().stop();
        this.clearSummonedGolems(level);
    }

    @Override
    public void die(DamageSource cause) {
        if (this.level() instanceof ServerLevel server) {
            BlizzardRegistry.get(server).removeOwnedBy(this.getUUID());
            this.clearSummonedGolems(server);
        }
        super.die(cause);
    }

    // ==================== 城堡归属与边界 ====================

    /** 绑定到一座冰雪城堡：origin 为城堡模板最小角（包围盒最小角） */
    public void bindHome(BlockPos origin) {
        this.homeMin = origin;
        this.homeMax = origin.offset(
            IceCastleStructure.SIZE_X - 1,
            IceCastleStructure.SIZE_Y - 1,
            IceCastleStructure.SIZE_Z - 1);
        this.homeAnchor = this.blockPosition();
        this.homeLookupCooldown = 40;
    }

    /** 刷怪蛋放进城堡时懒绑定：每 40 tick 查一次所在结构是否冰雪城堡 */
    private void ensureHome(ServerLevel level) {
        if (this.homeMin != null) {
            return;
        }
        if (--this.homeLookupCooldown > 0) {
            return;
        }
        this.homeLookupCooldown = 40;
        // 只查已加载区块，避免结构查询触发主线程同步加载区块
        BlockPos here = this.blockPosition();
        if (!level.hasChunk(here.getX() >> 4, here.getZ() >> 4)) {
            return;
        }
        StructureStart start = level.structureManager().getStructureWithPieceAt(this.blockPosition(),
            holder -> holder.unwrapKey().map(key -> key.identifier().equals(CASTLE_STRUCTURE_ID)).orElse(false));
        if (start == null || !start.isValid()) {
            return;
        }
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof IceCastlePiece) {
                BoundingBox box = piece.getBoundingBox();
                this.homeMin = new BlockPos(box.minX(), box.minY(), box.minZ());
                this.homeMax = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
                this.homeAnchor = this.blockPosition();
                return;
            }
        }
    }

    /** 女皇不能离开冰雪城堡：一旦出界立即拉回王座前的锚点 */
    private void enforceHome(ServerLevel level) {
        if (this.homeMin == null || this.homeMax == null || this.homeAnchor == null) {
            return;
        }
        BlockPos p = this.blockPosition();
        if (p.getX() >= this.homeMin.getX() && p.getX() <= this.homeMax.getX()
            && p.getY() >= this.homeMin.getY() - 2 && p.getY() <= this.homeMax.getY() + 2
            && p.getZ() >= this.homeMin.getZ() && p.getZ() <= this.homeMax.getZ()) {
            return;
        }
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.teleportTo(level, this.homeAnchor.getX() + 0.5D, this.homeAnchor.getY(), this.homeAnchor.getZ() + 0.5D,
            Set.of(), this.getYRot(), this.getXRot(), true);
    }

    /** 把寻路目标钳制在城堡包围盒内（留 1 格边距） */
    private BlockPos clampToHome(BlockPos pos) {
        if (this.homeMin == null || this.homeMax == null) {
            return pos;
        }
        return new BlockPos(
            Mth.clamp(pos.getX(), this.homeMin.getX() + 1, this.homeMax.getX() - 1),
            Mth.clamp(pos.getY(), this.homeMin.getY() + 1, this.homeMax.getY() - 1),
            Mth.clamp(pos.getZ(), this.homeMin.getZ() + 1, this.homeMax.getZ() - 1));
    }

    // ==================== 每 tick 维护 ====================

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        this.ensureHome(level);
        this.enforceHome(level);

        if (this.cdSpike > 0) this.cdSpike--;
        if (this.cdBolts > 0) this.cdBolts--;
        if (this.cdGolems > 0) this.cdGolems--;
        if (this.cdNova > 0) this.cdNova--;
        if (this.cdBlizzard > 0) this.cdBlizzard--;
        if (this.globalCastCooldown > 0) this.globalCastCooldown--;
        if (this.meleeCooldown > 0) this.meleeCooldown--;

        this.tickPendingSpikes(level);

        if (this.enraged) {
            LivingEntity target = this.getTarget();
            if (target == null || !target.isAlive()) {
                this.calmDown(level);
            } else if (this.distanceToSqr(target) <= TRACK_RANGE_SQ) {
                this.angerTicks = ANGER_LINGER_TICKS;
            } else if (--this.angerTicks <= 0) {
                this.calmDown(level);
            }
            if (this.enraged && this.tickCount % 20 == 0) {
                this.maintainSummonedGolems(level);
            }
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level() instanceof ServerLevel server) {
            // 战斗时每 tick 在所有 AI/移动控制之后强制面朝目标：
            // LookControl 只转头部且有偏航上限，走位/后撤时身体会朝向移动方向，导致看起来不面对敌人
            if (this.enraged) {
                LivingEntity target = this.getTarget();
                if (target != null && target.isAlive() && this.distanceToSqr(target) <= TRACK_RANGE_SQ) {
                    this.faceTarget(target);
                }
            }
            if (this.tickCount % 7 == 0) {
                server.sendParticles(ParticleTypes.SNOWFLAKE,
                    this.getX(), this.getY() + 0.1D, this.getZ(), 1,
                    0.35D, 0.05D, 0.35D, 0.0D);
            }
        }
    }

    /** 让身体、头部与视线都正对目标（偏航 + 俯仰） */
    private void faceTarget(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        double dy = target.getEyeY() - this.getEyeY();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dy, horizontal) * (180.0D / Math.PI)));
        this.setYRot(yaw);
        this.setYBodyRot(yaw);
        this.setYHeadRot(yaw);
        this.setXRot(pitch);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.POWDER_SNOW_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.GLASS_BREAK;
    }

    /** 两次近战攻击间隔：按 ATTACK_SPEED=0.3 换算为 66 tick（约 3.3 秒） */
    public int getAttackIntervalTicks() {
        double speed = this.getAttributeValue(Attributes.ATTACK_SPEED);
        return speed > 0.0D ? Math.max(10, Mth.floor(20.0D / speed)) : 66;
    }

    // ==================== 存档 ====================

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Enraged", this.enraged);
        if (this.homeMin != null && this.homeMax != null && this.homeAnchor != null) {
            output.putIntArray("HomeMin", new int[]{this.homeMin.getX(), this.homeMin.getY(), this.homeMin.getZ()});
            output.putIntArray("HomeMax", new int[]{this.homeMax.getX(), this.homeMax.getY(), this.homeMax.getZ()});
            output.putIntArray("HomeAnchor", new int[]{this.homeAnchor.getX(), this.homeAnchor.getY(), this.homeAnchor.getZ()});
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        boolean wasEnraged = input.getBooleanOr("Enraged", false);
        int[] min = input.getIntArray("HomeMin").orElse(null);
        int[] max = input.getIntArray("HomeMax").orElse(null);
        int[] anchor = input.getIntArray("HomeAnchor").orElse(null);
        if (min != null && max != null && anchor != null && min.length == 3 && max.length == 3 && anchor.length == 3) {
            this.homeMin = new BlockPos(min[0], min[1], min[2]);
            this.homeMax = new BlockPos(max[0], max[1], max[2]);
            this.homeAnchor = new BlockPos(anchor[0], anchor[1], anchor[2]);
        }
        this.enraged = wasEnraged;
        this.angerTicks = wasEnraged ? 80 : 0;
    }

    // ==================== 近战与技能选择 ====================

    private void doMeleeAttack(ServerLevel level, LivingEntity target) {
        this.swing(InteractionHand.MAIN_HAND);
        this.doHurtTarget(level, target);
        this.meleeCooldown = this.getAttackIntervalTicks();
        level.sendParticles(ParticleTypes.SNOWFLAKE,
            target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
            16, 0.45D, 0.5D, 0.45D, 0.03D);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 0.8F, 1.35F);
    }

    /** 技能优先级：冰刺（贴身）> 雪傀儡 > 冰弹 > 冰锥 > 暴风雪，受各自冷却与全局施法间隔限制 */
    private void tryUseCombatSkill(ServerLevel level, LivingEntity target) {
        if (this.globalCastCooldown > 0) {
            return;
        }
        double dist = Math.sqrt(this.distanceToSqr(target));

        // 第四式：半径 7 格圆形冰刺
        if (dist <= 7.6D && this.cdNova <= 0) {
            this.castIceNova(level);
            this.cdNova = 200;
            this.globalCastCooldown = 25;
            return;
        }
        // 第三式：召唤 3 只雪傀儡（已有存活个体时补足到 3 只）
        if (dist <= 36.0D && this.cdGolems <= 0 && this.countSummonedGolems(level) < MAX_SUMMONED_GOLEMS) {
            if (this.castSummonGolems(level, target)) {
                this.cdGolems = 520;
                this.globalCastCooldown = 25;
                return;
            }
        }
        // 第二式：周身冰弹齐射
        if (dist >= 2.0D && dist <= 48.0D && this.cdBolts <= 0) {
            this.castIceBolts(level, target);
            this.cdBolts = 140;
            this.globalCastCooldown = 25;
            return;
        }
        // 第一式：目标脚下冰锥
        if (dist >= 2.0D && dist <= 44.0D && this.cdSpike <= 0) {
            this.castIceSpike(level, target);
            this.cdSpike = 160;
            this.globalCastCooldown = 25;
            return;
        }
        // 第五式：100 格暴风雪
        if (dist <= TRACK_RANGE && this.cdBlizzard <= 0
            && !BlizzardRegistry.get(level).hasOwner(this.getUUID())) {
            this.castBlizzard(level);
            this.cdBlizzard = 700;
            this.globalCastCooldown = 40;
        }
    }

    /** 可被女皇技能伤害的目标：玩家、敌对生物、以及她当前锁定的目标；不含她自己、雪傀儡与其他女皇 */
    private boolean isHostileTarget(LivingEntity entity) {
        if (entity == this || !entity.isAlive() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof IceQueenEntity) {
            return false;
        }
        if (entity.getTags().contains(SUMMON_TAG)) {
            return false;
        }
        if (entity instanceof Player) {
            return true;
        }
        if (entity == this.getTarget()) {
            return true;
        }
        return entity instanceof Enemy;
    }

    // ==================== 第一式：目标脚下冰锥 ====================

    private void castIceSpike(ServerLevel level, LivingEntity target) {
        double x = target.getX();
        double y = target.getY();
        double z = target.getZ();
        // 预警：目标脚下亮起一圈雪花环并播放冰晶落位音
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2.0D * i / 10.0D;
            level.sendParticles(ParticleTypes.SNOWFLAKE,
                x + Math.cos(a) * 1.3D, y + 0.15D, z + Math.sin(a) * 1.3D,
                1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        level.playSound(null, x, y, z, SoundEvents.GLASS_PLACE, SoundSource.HOSTILE, 0.7F, 0.6F);
        this.pendingSpikes.add(new PendingSpike(x, y, z, level.getGameTime() + SPIKE_DELAY_TICKS));
    }

    private void tickPendingSpikes(ServerLevel level) {
        if (this.pendingSpikes.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        Iterator<PendingSpike> it = this.pendingSpikes.iterator();
        while (it.hasNext()) {
            PendingSpike spike = it.next();
            if (now >= spike.fireTick()) {
                it.remove();
                this.detonateSpike(level, spike.x(), spike.y(), spike.z());
            }
        }
    }

    private void detonateSpike(ServerLevel level, double x, double y, double z) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
            x, y + 0.1D, z, 30, 0.32D, 0.05D, 0.32D, 0.38D);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
            x, y + 0.1D, z, 16, 0.22D, 0.05D, 0.22D, 0.5D);
        level.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 0.5D, z, 20, 0.4D, 0.35D, 0.4D, 0.08D);
        level.sendParticles(ParticleTypes.CLOUD, x, y + 0.05D, z, 8, 0.35D, 0.02D, 0.35D, 0.03D);
        level.playSound(null, x, y, z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.0F, 0.9F);
        level.playSound(null, x, y, z, SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 0.9F, 0.7F);

        AABB area = new AABB(x - 1.8D, y - 0.6D, z - 1.8D, x + 1.8D, y + 3.0D, z + 1.8D);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, area, this::isHostileTarget)) {
            if (victim.hurtServer(level, level.damageSources().mobAttack(this), 18.0F)) {
                ColdEffect.apply(victim, 100);
                victim.push(0.0D, 0.32D, 0.0D);
            }
        }
    }

    // ==================== 第二式：周身冰弹 ====================

    private void castIceBolts(ServerLevel level, LivingEntity target) {
        int count = 6;
        double startAngle = this.random.nextDouble() * Math.PI * 2.0D;
        Vec3 aimPoint = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ());
        double speed = 1.15D;
        for (int i = 0; i < count; i++) {
            double angle = startAngle + Math.PI * 2.0D * i / count;
            double px = this.getX() + Math.cos(angle) * 1.7D;
            double pz = this.getZ() + Math.sin(angle) * 1.7D;
            double py = this.getY() + 1.1D + (i % 2 == 0 ? 0.0D : 0.5D);
            IceBoltEntity bolt = new IceBoltEntity(level, this, new ItemStack(EndReverie.ICE_BOLT.get()));
            bolt.snapTo(px, py, pz, this.getYRot(), 0.0F);
            Vec3 from = new Vec3(px, py, pz);
            // 按雪球重力（0.03 格/tick²）补偿落点，保证远距离也能打中目标躯干
            double flightTicks = from.distanceTo(aimPoint) / speed;
            Vec3 aim = aimPoint.add(0.0D, 0.5D * 0.03D * flightTicks * flightTicks, 0.0D);
            Vec3 dir = aim.subtract(from);
            if (dir.lengthSqr() < 1.0E-4D) {
                dir = new Vec3(0.0D, -0.1D, 0.0D);
            }
            dir = dir.normalize();
            bolt.shoot(dir.x, dir.y, dir.z, (float) speed, 0.6F);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 1.6D, this.getZ(),
            24, 1.2D, 0.6D, 1.2D, 0.05D);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.SNOWBALL_THROW, SoundSource.HOSTILE, 1.0F, 0.7F);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.GLASS_PLACE, SoundSource.HOSTILE, 0.8F, 0.6F);
    }

    // ==================== 第三式：召唤雪傀儡 ====================

    private int countSummonedGolems(ServerLevel level) {
        return level.getEntitiesOfClass(SnowGolem.class, this.getBoundingBox().inflate(112.0D),
            g -> g.isAlive() && g.getTags().contains(SUMMON_TAG)).size();
    }

    private boolean castSummonGolems(ServerLevel level, LivingEntity target) {
        int existing = this.countSummonedGolems(level);
        int toSpawn = Math.max(1, MAX_SUMMONED_GOLEMS - existing);
        int spawned = 0;
        double baseAngle = this.random.nextDouble() * Math.PI * 2.0D;
        for (int i = 0; i < MAX_SUMMONED_GOLEMS && spawned < toSpawn; i++) {
            double angle = baseAngle + Math.PI * 2.0D * i / MAX_SUMMONED_GOLEMS;
            int gx = Mth.floor(this.getX() + Math.cos(angle) * 2.6D);
            int gz = Mth.floor(this.getZ() + Math.sin(angle) * 2.6D);
            BlockPos ground = this.findGround(level, gx, gz);
            double sx = ground != null ? ground.getX() + 0.5D : this.getX() + Math.cos(angle) * 2.0D;
            double sy = ground != null ? ground.getY() : this.getY();
            double sz = ground != null ? ground.getZ() + 0.5D : this.getZ() + Math.sin(angle) * 2.0D;
            SnowGolem golem = EntityType.SNOW_GOLEM.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (golem == null) {
                continue;
            }
            golem.snapTo(sx, sy, sz, this.random.nextFloat() * 360.0F, 0.0F);
            golem.addTag(SUMMON_TAG);
            golem.addTag(SUMMON_EXPIRE_PREFIX + (level.getGameTime() + GOLEM_LIFETIME_TICKS));
            golem.setPersistenceRequired();
            golem.setTarget(target);
            if (level.addFreshEntity(golem)) {
                spawned++;
                level.sendParticles(ParticleTypes.SNOWFLAKE, sx, sy + 0.9D, sz, 12, 0.3D, 0.5D, 0.3D, 0.03D);
                level.sendParticles(ParticleTypes.POOF, sx, sy + 0.6D, sz, 6, 0.25D, 0.3D, 0.25D, 0.02D);
            }
        }
        if (spawned > 0) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.SNOW_PLACE, SoundSource.HOSTILE, 1.0F, 1.1F);
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.SNOW_GOLEM_SHEAR, SoundSource.HOSTILE, 0.8F, 1.2F);
        }
        return spawned > 0;
    }

    /** 在 (x,z) 附近自女皇脚底上下数格内寻找可站立的空位；找不到返回 null */
    private BlockPos findGround(ServerLevel level, int x, int z) {
        int base = Mth.floor(this.getY());
        for (int y = base + 2; y >= base - 6; y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (!level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir()) {
                continue;
            }
            BlockState below = level.getBlockState(p.below());
            if (!below.isAir() && below.getFluidState().isEmpty() && below.isFaceSturdy(level, p.below(), Direction.UP)) {
                return p;
            }
        }
        return null;
    }

    /** 每 20 tick 维护一次雪傀儡：到期融化、目标保持一致 */
    private void maintainSummonedGolems(ServerLevel level) {
        LivingEntity target = this.getTarget();
        long now = level.getGameTime();
        List<SnowGolem> golems = level.getEntitiesOfClass(SnowGolem.class, this.getBoundingBox().inflate(112.0D),
            g -> g.getTags().contains(SUMMON_TAG));
        for (SnowGolem golem : golems) {
            if (golemExpireTick(golem) <= now) {
                level.sendParticles(ParticleTypes.SNOWFLAKE, golem.getX(), golem.getY() + 0.8D, golem.getZ(),
                    12, 0.3D, 0.5D, 0.3D, 0.03D);
                golem.discard();
                continue;
            }
            if (target != null && target.isAlive() && golem.getTarget() != target
                && golem.distanceToSqr(target) <= TRACK_RANGE_SQ) {
                golem.setTarget(target);
            }
        }
    }

    private void clearSummonedGolems(ServerLevel level) {
        List<SnowGolem> golems = level.getEntitiesOfClass(SnowGolem.class, this.getBoundingBox().inflate(112.0D),
            g -> g.getTags().contains(SUMMON_TAG));
        for (SnowGolem golem : golems) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, golem.getX(), golem.getY() + 0.8D, golem.getZ(),
                12, 0.3D, 0.5D, 0.3D, 0.03D);
            golem.discard();
        }
    }

    private static long golemExpireTick(SnowGolem golem) {
        for (String tag : golem.getTags()) {
            if (tag.startsWith(SUMMON_EXPIRE_PREFIX)) {
                try {
                    return Long.parseLong(tag.substring(SUMMON_EXPIRE_PREFIX.length()));
                } catch (NumberFormatException ignored) {
                    // 标签异常时按不过期处理，由女皇平静/死亡时统一清除
                }
            }
        }
        return Long.MAX_VALUE;
    }

    // ==================== 第四式：半径 7 格圆形冰刺 ====================

    private void castIceNova(ServerLevel level) {
        double cx = this.getX();
        double cy = this.getY();
        double cz = this.getZ();
        // 圆形范围内随机升起冰刺碎屑
        for (int i = 0; i < 34; i++) {
            double a = this.random.nextDouble() * Math.PI * 2.0D;
            double r = Math.sqrt(this.random.nextDouble()) * 6.8D;
            double px = cx + Math.cos(a) * r;
            double pz = cz + Math.sin(a) * r;
            double py = this.findSpikeParticleY(level, px, cy, pz);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                px, py + 0.1D, pz, 2, 0.14D, 0.08D, 0.14D, 0.38D);
            if (i % 2 == 0) {
                level.sendParticles(ParticleTypes.SNOWFLAKE, px, py + 0.3D, pz, 1, 0.1D, 0.1D, 0.1D, 0.08D);
            }
        }
        // 半径 7 的环形波纹，明确标示攻击范围
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2.0D * i / 48.0D;
            double px = cx + Math.cos(a) * 7.0D;
            double pz = cz + Math.sin(a) * 7.0D;
            double py = this.findSpikeParticleY(level, px, cy, pz);
            level.sendParticles(ParticleTypes.SNOWFLAKE, px, py + 0.25D, pz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        level.playSound(null, cx, cy, cz, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.2F, 0.6F);
        level.playSound(null, cx, cy, cz, SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 1.1F, 0.6F);

        AABB area = new AABB(cx - 7.0D, cy - 3.5D, cz - 7.0D, cx + 7.0D, cy + 6.0D, cz + 7.0D);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, area, this::isHostileTarget)) {
            double dx = victim.getX() - cx;
            double dz = victim.getZ() - cz;
            if (dx * dx + dz * dz > 7.0D * 7.0D) {
                continue;
            }
            if (victim.hurtServer(level, level.damageSources().mobAttack(this), 18.0F)) {
                ColdEffect.apply(victim, 100);
                victim.push(dx * 0.09D, 0.32D, dz * 0.09D);
            }
        }
    }

    /** 粒子落点：从基准高度向上 2 格到向下 4 格内找「空气且脚下非空气」的地面；找不到就用基准高度 */
    private double findSpikeParticleY(ServerLevel level, double x, double baseY, double z) {
        int base = Mth.floor(baseY);
        for (int dy = 2; dy >= -4; dy--) {
            BlockPos p = BlockPos.containing(x, base + dy, z);
            if (level.getBlockState(p).isAir() && !level.getBlockState(p.below()).isAir()) {
                return p.getY();
            }
        }
        return baseY;
    }

    // ==================== 第五式：100 格暴风雪 ====================

    private void castBlizzard(ServerLevel level) {
        BlizzardRegistry.get(level).add(new BlizzardRegistry.Blizzard(
            this.getX(), this.getY(), this.getZ(), BlizzardRegistry.RADIUS,
            level.getGameTime() + ColdEffect.DURATION_TICKS, this.getUUID()));
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.WEATHER_RAIN, SoundSource.HOSTILE, 0.9F, 0.6F);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 1.0F, 0.5F);
        level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 4.0D, this.getZ(),
            100, 7.0D, 2.5D, 7.0D, 0.15D);
    }

    // ==================== 战斗 AI ====================

    /**
     * 激怒后的战斗目标：以远程施法为主——面向目标，保持 12~26 格交战距离带：
     * 目标逼近到 12 格内就向后/侧向拉开，超出 26 格才靠近到约 19 格，带内站定施法；
     * 冷却好了就按优先级释放技能，只有目标贴到近战距离才近战。
     */
    private static class IceQueenCombatGoal extends Goal {
        private final IceQueenEntity mob;
        private final double speedModifier;
        private int repathCooldown;

        IceQueenCombatGoal(IceQueenEntity mob, double speedModifier) {
            this.mob = mob;
            this.speedModifier = speedModifier;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.mob.getTarget();
            if (target == null || !target.isAlive() || !this.mob.isEnraged()) {
                return false;
            }
            return this.mob.distanceToSqr(target) <= TRACK_RANGE_SQ;
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = this.mob.getTarget();
            return target != null && target.isAlive() && this.mob.isEnraged();
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
        }

        @Override
        public void stop() {
            this.mob.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = this.mob.getTarget();
            if (target == null || !(this.mob.level() instanceof ServerLevel level)) {
                return;
            }
            this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);

            // 只有目标贴到近战距离才抡杖近战；其余时间保持远程走位
            if (this.mob.isWithinMeleeAttackRange(target)) {
                this.mob.getNavigation().stop();
                this.repathCooldown = 0;
                if (this.mob.meleeCooldown <= 0) {
                    this.mob.doMeleeAttack(level, target);
                }
            } else if (--this.repathCooldown <= 0) {
                this.repathCooldown = 10;
                double dist = Math.sqrt(this.mob.distanceToSqr(target));
                if (dist < PREFERRED_MIN_DIST) {
                    // 被近身：向后/侧向拉开距离
                    this.moveToRange(target, RETREAT_STOP_DIST);
                } else if (dist > PREFERRED_MAX_DIST) {
                    // 离得太远：靠近到射程带内即停
                    this.moveToRange(target, APPROACH_STOP_DIST);
                } else {
                    // 距离合适：站定施法
                    this.mob.getNavigation().stop();
                }
            }
            this.mob.tryUseCombatSkill(level, target);
        }

        /**
         * 以目标为圆心，把女皇带到距目标 wantDist 格的位置（方向取「目标→女皇」连线延长线），
         * 目标点钳制在城堡内；正后方无路可走时依次尝试 ±55°、±100° 绕开。
         */
        private void moveToRange(LivingEntity target, double wantDist) {
            double dx = this.mob.getX() - target.getX();
            double dz = this.mob.getZ() - target.getZ();
            double len = Math.hypot(dx, dz);
            if (len < 1.0E-3D) {
                dx = 1.0D;
                dz = 0.0D;
                len = 1.0D;
            }
            dx /= len;
            dz /= len;
            int baseY = this.mob.blockPosition().getY();
            double[] offsets = {0.0D, 55.0D, -55.0D, 100.0D, -100.0D};
            for (double offset : offsets) {
                double rad = Math.toRadians(offset);
                double cos = Math.cos(rad);
                double sin = Math.sin(rad);
                double rx = dx * cos - dz * sin;
                double rz = dx * sin + dz * cos;
                BlockPos dest = this.mob.clampToHome(new BlockPos(
                    Mth.floor(target.getX() + rx * wantDist),
                    baseY,
                    Mth.floor(target.getZ() + rz * wantDist)));
                if (dest.equals(this.mob.blockPosition())) {
                    continue;
                }
                Path path = this.mob.getNavigation().createPath(dest, 1);
                if (path != null) {
                    this.mob.getNavigation().moveTo(path, this.speedModifier);
                    return;
                }
            }
            // 实在无处可走（被逼到角落）：原地站定施法/近战
            this.mob.getNavigation().stop();
        }
    }
}
