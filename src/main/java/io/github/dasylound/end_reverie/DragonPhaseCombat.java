package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.accessor.ServerPlayerGameModeAccessor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonChargePlayerPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

/**
 * 末影龙分阶段战斗机制（p1 / p2 以半血为界：血量 &gt;= 50% 为 p1，&lt; 50% 为 p2）：
 * <ul>
 *   <li>龙威（仅 p1）：每 20 tick 给附近（默认 32 格）的非创造/旁观玩家随机施加
 *       「虚弱 / 缓慢 / 脆化」1 级、持续 5 秒；若该玩家此刻正在挖方块，则从
 *       「虚弱 / 缓慢 / 脆化 / 打断挖掘」四种里随机一种。</li>
 *   <li>龙牙（追击阶段：扫射 STRAFE_PLAYER 与俯冲 CHARGING_PLAYER）：每隔一段时间在最近玩家脚下
 *       先弹出小刺（预警）；预警结束后在玩家周围随机长出一圈小尖刺并造成较低魔法伤害；
 *       一圈尖刺消失后中央小刺石化，长出 3~9 格高、底粗尖细的冰刺状末地石刺。玩家距黑曜石柱表面
 *       不超过 2 格时，预警小刺从柱体侧面弹出，石化后改为沿朝玩家的水平方向长出 3~9 格长的冰刺状黑曜石刺。</li>
 *   <li>脆化伤害：每级额外 +2 点（在护甲结算之后），额外部分可被抗性提升按每级 20% 减免。</li>
 * </ul>
 * 吐息（飞行时额外龙息火球）的阶段切换与索敌在 {@code EnderDragonBreathRateMixin} 里。
 */
public final class DragonPhaseCombat {

    /** 龙威作用半径（格） */
    public static final double AURA_RADIUS = 32.0D;
    /** 龙威触发间隔（tick） */
    public static final int AURA_INTERVAL_TICKS = 20;
    /** 龙威 debuff 持续时间（tick） */
    public static final int AURA_DURATION_TICKS = 100;
    /** 龙威 debuff 等级（0 = 1 级） */
    public static final int AURA_AMPLIFIER = 0;

    /** 龙牙间隔：p1 / p2（tick） */
    public static final int TEETH_INTERVAL_P1 = 100;
    public static final int TEETH_INTERVAL_P2 = 50;
    /** 预警小刺存在时间（tick），结束后长出一圈尖刺 */
    public static final int TEETH_WARN_TICKS = 15;
    /** 一圈尖刺存在时间（tick），结束后中央尖刺石化 */
    public static final int TEETH_RING_TICKS = 10;
    /** 一圈尖刺的随机伤害（魔法伤害） */
    public static final float TEETH_RING_DAMAGE = 2.0F;
    /** 一圈尖刺的半径范围（格） */
    public static final double TEETH_RING_MIN_RADIUS = 1.4D;
    public static final double TEETH_RING_MAX_RADIUS = 2.6D;
    public static final int TEETH_MIN_HEIGHT = 3;
    public static final int TEETH_MAX_HEIGHT = 9;
    /** 距离黑曜石柱表面不超过该格数时改为从柱体横向刺出黑曜石刺 */
    public static final double TEETH_PILLAR_RANGE = 2.0D;
    /** 龙牙索敌半径 */
    private static final double TEETH_TARGET_RANGE = 64.0D;

    /** 小刺（预警）方块：末地石砖墙的细柱，视觉上像刚冒头的小尖刺 */
    private static final BlockState WARN_STATE = Blocks.END_STONE_BRICK_WALL.defaultBlockState();

    private static final List<PendingTooth> PENDING = new ArrayList<>();

    private DragonPhaseCombat() {}

    /** p2：血量低于一半（刚好半血仍算 p1） */
    public static boolean isSecondPhase(EnderDragon dragon) {
        return dragon.getHealth() < dragon.getMaxHealth() * 0.5F;
    }

    /** 末影龙每 tick（服务端）调用 */
    public static void tickDragon(EnderDragon dragon, ServerLevel level) {
        if (level.isClientSide()) return;
        boolean phaseTwo = isSecondPhase(dragon);

        // 龙威：仅 p1，每 20 tick 一次
        if (!phaseTwo && dragon.tickCount % AURA_INTERVAL_TICKS == 0) {
            applyDragonAura(dragon, level);
        }

        // 龙牙：追击阶段（扫射 / 俯冲）
        DragonPhaseInstance phase = dragon.getPhaseManager().getCurrentPhase();
        boolean chasing = phase instanceof DragonStrafePlayerPhase || phase instanceof DragonChargePlayerPhase;
        if (chasing) {
            int interval = phaseTwo ? TEETH_INTERVAL_P2 : TEETH_INTERVAL_P1;
            if (dragon.tickCount % interval == 0) {
                plantTeeth(dragon, level);
            }
        }

        // 锁血无敌护盾：同步状态给客户端渲染，并补充环境粒子
        EndDragonEncounterRules.tickDragonShield(dragon, level);
    }

    // ==================== 龙威 ====================

    private static void applyDragonAura(EnderDragon dragon, ServerLevel level) {
        double radiusSq = AURA_RADIUS * AURA_RADIUS;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            if (player.distanceToSqr(dragon) > radiusSq) continue;

            // 正在挖掘：三种 debuff + 打断挖掘 共 4 选 1；否则 3 选 1
            boolean mining = isMining(player);
            int pick = level.random.nextInt(mining ? 4 : 3);
            if (pick == 3) {
                if (interruptMining(player)) continue;
                pick = level.random.nextInt(3);
            }
            Holder<MobEffect> effect = switch (pick) {
                case 0 -> MobEffects.WEAKNESS;
                case 1 -> MobEffects.SLOWNESS;
                default -> EndReverie.BRITTLE.getHolder().orElseThrow();
            };
            player.addEffect(new MobEffectInstance(effect, AURA_DURATION_TICKS, AURA_AMPLIFIER));
        }
    }

    private static boolean isMining(ServerPlayer player) {
        ServerPlayerGameMode gameMode = player.gameMode;
        if (gameMode == null) return false;
        return ((ServerPlayerGameModeAccessor) gameMode).endReverie$isDestroyingBlock();
    }

    /** 若玩家此刻正在挖方块则打断（服务端清状态 + 通知客户端停手）；成功打断返回 true */
    private static boolean interruptMining(ServerPlayer player) {
        ServerPlayerGameMode gameMode = player.gameMode;
        if (gameMode == null) return false;
        ServerPlayerGameModeAccessor accessor = (ServerPlayerGameModeAccessor) gameMode;
        if (!accessor.endReverie$isDestroyingBlock()) return false;
        BlockPos pos = accessor.endReverie$getDestroyPos();
        accessor.endReverie$setDestroyingBlock(false);
        accessor.endReverie$setHasDelayedDestroy(false);
        if (pos != null) {
            // 客户端 mixin：收到自己的 progress = -1 时立即 stopDestroyBlock
            player.connection.send(new ClientboundBlockDestructionPacket(player.getId(), pos, -1));
            if (player.level() instanceof ServerLevel level) {
                level.destroyBlockProgress(player.getId(), pos, -1);
            }
        }
        return true;
    }

    // ==================== 龙牙 ====================

    private static void plantTeeth(EnderDragon dragon, ServerLevel level) {
        ServerPlayer target = nearestTargetablePlayer(level, dragon.position(), TEETH_TARGET_RANGE);
        if (target == null) return;

        int length = TEETH_MIN_HEIGHT + level.random.nextInt(TEETH_MAX_HEIGHT - TEETH_MIN_HEIGHT + 1);
        SpikeFeature.EndSpike pillar = nearestPillar(level, target.getX(), target.getZ(), TEETH_PILLAR_RANGE);
        if (pillar != null) {
            plantPillarTeeth(level, target, pillar, length);
            return;
        }

        BlockPos base = target.blockPosition();
        BlockState prev = level.getBlockState(base);
        boolean warnPlaced = false;
        if (prev.isAir() || prev.canBeReplaced()) {
            level.setBlock(base, WARN_STATE, Block.UPDATE_ALL);
            warnPlaced = true;
        }
        level.playSound(null, base, SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 1.0F, 0.7F);
        PENDING.add(new PendingTooth(level, base, base, new BlockPos(0, 1, 0), prev, warnPlaced, false, length,
            level.getGameTime() + TEETH_WARN_TICKS, 0, new ArrayList<>()));
    }

    /** 黑曜石柱的龙牙：小刺从柱体侧面弹出，随后沿朝玩家的水平方向长出黑曜石刺 */
    private static void plantPillarTeeth(ServerLevel level, ServerPlayer target, SpikeFeature.EndSpike pillar,
                                         int length) {
        double dx = target.getX() - (pillar.getCenterX() + 0.5D);
        double dz = target.getZ() - (pillar.getCenterZ() + 0.5D);
        int stepX;
        int stepZ;
        if (Math.abs(dx) >= Math.abs(dz)) {
            stepX = dx >= 0.0D ? 1 : -1;
            stepZ = 0;
        } else {
            stepX = 0;
            stepZ = dz >= 0.0D ? 1 : -1;
        }
        // 柱体沿该方向最外一格是 center + r，再往外的第一格是 center + r + 1
        int edge = pillar.getRadius() + 1;
        BlockPos base = new BlockPos(pillar.getCenterX() + stepX * edge, target.blockPosition().getY(),
            pillar.getCenterZ() + stepZ * edge);

        BlockState prev = level.getBlockState(base);
        boolean warnPlaced = false;
        if (prev.isAir() || prev.canBeReplaced()) {
            level.setBlock(base, WARN_STATE, Block.UPDATE_ALL);
            warnPlaced = true;
        }
        level.playSound(null, base, SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 1.0F, 0.7F);
        PENDING.add(new PendingTooth(level, base, target.blockPosition(), new BlockPos(stepX, 0, stepZ), prev,
            warnPlaced, true, length, level.getGameTime() + TEETH_WARN_TICKS, 0, new ArrayList<>()));
    }

    /** 服务端每 tick 推进所有待生成的大刺 */
    public static void onLevelTick(net.minecraftforge.event.TickEvent.LevelTickEvent.Post event) {
        tickPendingTeeth(event.level());
    }

    private static void tickPendingTeeth(Level level) {
        if (!(level instanceof ServerLevel serverLevel) || PENDING.isEmpty()) return;
        long now = serverLevel.getGameTime();
        Iterator<PendingTooth> it = PENDING.iterator();
        while (it.hasNext()) {
            PendingTooth tooth = it.next();
            if (now - tooth.growAtTick > 400L) { // 所属世界已卸载等异常情况，丢弃避免残留引用
                it.remove();
                continue;
            }
            if (tooth.level != serverLevel) continue;
            if (now < tooth.growAtTick) continue;
            if (tooth.stage == 0) {
                spawnRingAndDamage(tooth);
                tooth.stage = 1;
                tooth.growAtTick = now + TEETH_RING_TICKS;
                continue;
            }
            it.remove();
            grow(tooth);
        }
    }

    /** 预警结束：在玩家周围随机长出一圈小尖刺并造成较低魔法伤害 */
    private static void spawnRingAndDamage(PendingTooth tooth) {
        ServerLevel level = tooth.level;
        BlockPos center = tooth.ringCenter;
        int count = 6 + level.random.nextInt(4);
        HashSet<BlockPos> placed = new HashSet<>();
        for (int i = 0; i < count; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double radius = TEETH_RING_MIN_RADIUS
                + level.random.nextDouble() * (TEETH_RING_MAX_RADIUS - TEETH_RING_MIN_RADIUS);
            int ox = Mth.floor(Math.cos(angle) * radius + 0.5D);
            int oz = Mth.floor(Math.sin(angle) * radius + 0.5D);
            if (ox == 0 && oz == 0) continue;
            BlockPos pos = findGroundSpot(level, center.getX() + ox, center.getZ() + oz, center.getY());
            if (pos == null || pos.equals(tooth.base) || !placed.add(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.canBeReplaced()) {
                level.setBlock(pos, WARN_STATE, Block.UPDATE_ALL);
                tooth.ringSpikes.add(pos);
            }
        }
        if (!tooth.ringSpikes.isEmpty()) {
            level.playSound(null, tooth.base, SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 0.9F, 1.25F);
        }

        // 魔法伤害：以玩家为中心 3 格内、上下 2 格内的存活实体
        AABB area = new AABB(center.getX() - 2.5D, center.getY() - 1.5D, center.getZ() - 2.5D,
            center.getX() + 3.5D, center.getY() + 2.5D, center.getZ() + 3.5D);
        for (Entity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) continue;
            if (living instanceof EnderDragon) continue;
            if (living instanceof ServerPlayer sp && (sp.isCreative() || sp.isSpectator())) continue;
            if (living instanceof Player pl && (pl.isCreative() || pl.isSpectator())) continue;
            living.hurtServer(level, level.damageSources().magic(), TEETH_RING_DAMAGE);
        }
    }

    /** 从给定高度附近往下找可站立的一个方块位置 */
    private static BlockPos findGroundSpot(ServerLevel level, int x, int z, int nearY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, nearY + 1, z);
        for (int dy = 1; dy >= -2; dy--) {
            pos.set(x, nearY + dy, z);
            BlockState state = level.getBlockState(pos);
            if (!(state.isAir() || state.canBeReplaced())) continue;
            BlockState below = level.getBlockState(pos.below());
            if (!below.isAir() && !below.canBeReplaced()) {
                return pos.immutable();
            }
        }
        return null;
    }

    private static void grow(PendingTooth tooth) {
        ServerLevel level = tooth.level;
        BlockState spike = tooth.obsidian ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.END_STONE.defaultBlockState();

        // 一圈小刺收回
        for (BlockPos ringPos : tooth.ringSpikes) {
            if (level.getBlockState(ringPos).is(WARN_STATE.getBlock())) {
                level.setBlock(ringPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        // 中央预警小刺收回（石化）
        if (tooth.warnPlaced && level.getBlockState(tooth.base).is(WARN_STATE.getBlock())) {
            level.setBlock(tooth.base,
                tooth.previousState == null || tooth.previousState.isAir()
                    ? Blocks.AIR.defaultBlockState() : tooth.previousState,
                Block.UPDATE_ALL);
        }

        boolean vertical = tooth.step.getY() != 0;
        // 冰刺形态：底圆半径随高度略增，逐层按圆形截面线性收尖（同原版 IceSpikeFeature 的层半径公式）
        int baseRadius = Math.max(1, tooth.length / 4 + level.random.nextInt(2));
        boolean grown = false;
        for (int layer = 0; layer < tooth.length; layer++) {
            float radius = (1.0F - layer / (float) tooth.length) * baseRadius;
            int limit = Mth.ceil(radius);
            BlockPos center = tooth.base.offset(
                tooth.step.getX() * layer, tooth.step.getY() * layer, tooth.step.getZ() * layer);
            if (layer > 0) {
                BlockState centerState = level.getBlockState(center);
                if (!(centerState.isAir() || centerState.canBeReplaced())) break;
            }
            for (int a = -limit; a <= limit; a++) {
                for (int b = -limit; b <= limit; b++) {
                    if (a != 0 || b != 0) {
                        float da = Math.abs(a) - 0.25F;
                        float db = Math.abs(b) - 0.25F;
                        if (da * da + db * db > radius * radius) continue;
                    }
                    int dx;
                    int dy;
                    int dz;
                    if (vertical) {
                        dx = a; dy = 0; dz = b;
                    } else if (tooth.step.getX() != 0) {
                        dy = a; dx = 0; dz = b;
                    } else {
                        dy = a; dx = b; dz = 0;
                    }
                    BlockPos pos = center.offset(dx, dy, dz);
                    boolean baseCenter = layer == 0 && a == 0 && b == 0;
                    if (!baseCenter) {
                        BlockState state = level.getBlockState(pos);
                        if (!(state.isAir() || state.canBeReplaced())) continue;
                    }
                    level.setBlock(pos, spike, Block.UPDATE_ALL);
                    grown = true;
                }
            }
        }
        if (!grown) return;

        level.playSound(null, tooth.base, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.0F, 0.7F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, spike),
            tooth.base.getX() + 0.5D, tooth.base.getY() + 0.5D, tooth.base.getZ() + 0.5D,
            28, 0.6D, 0.6D, 0.6D, 0.08D);
    }

    private static ServerPlayer nearestTargetablePlayer(ServerLevel level, Vec3 origin, double range) {
        ServerPlayer best = null;
        double bestDistSq = range * range;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            double distSq = player.distanceToSqr(origin);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = player;
            }
        }
        return best;
    }

    /** 找到玩家到柱体表面水平距离不超过 range 的最近黑曜石柱 */
    private static SpikeFeature.EndSpike nearestPillar(ServerLevel level, double x, double z, double range) {
        SpikeFeature.EndSpike best = null;
        double bestDist = range;
        for (SpikeFeature.EndSpike spike : SpikeFeature.getSpikesForLevel(level)) {
            double dx = x - (spike.getCenterX() + 0.5D);
            double dz = z - (spike.getCenterZ() + 0.5D);
            double dist = Math.sqrt(dx * dx + dz * dz) - spike.getRadius();
            if (dist <= bestDist) {
                bestDist = dist;
                best = spike;
            }
        }
        return best;
    }

    private static final class PendingTooth {
        final ServerLevel level;
        final BlockPos base;
        final BlockPos ringCenter;
        final BlockPos step;
        final BlockState previousState;
        final boolean warnPlaced;
        final boolean obsidian;
        final int length;
        long growAtTick;
        int stage;
        final List<BlockPos> ringSpikes;

        PendingTooth(ServerLevel level, BlockPos base, BlockPos ringCenter, BlockPos step,
                     BlockState previousState, boolean warnPlaced, boolean obsidian, int length,
                     long growAtTick, int stage, List<BlockPos> ringSpikes) {
            this.level = level;
            this.base = base;
            this.ringCenter = ringCenter;
            this.step = step;
            this.previousState = previousState;
            this.warnPlaced = warnPlaced;
            this.obsidian = obsidian;
            this.length = length;
            this.growAtTick = growAtTick;
            this.stage = stage;
            this.ringSpikes = ringSpikes;
        }
    }

    // ==================== 脆化 ====================

    /** 脆化额外伤害：每级 +2，结算在护甲之后（LivingDamageEvent），额外部分再按抗性提升比例减免 */
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) return;
        float amount = event.getAmount();
        if (amount <= 0.0F) return;

        MobEffectInstance brittle = entity.getEffect(EndReverie.BRITTLE.getHolder().orElseThrow());
        if (brittle == null) return;

        float extra = BrittleEffect.DAMAGE_PER_LEVEL * (brittle.getAmplifier() + 1);
        MobEffectInstance resistance = entity.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) {
            float cut = Math.min(1.0F, 0.2F * (resistance.getAmplifier() + 1));
            extra *= 1.0F - cut;
        }
        event.setAmount(amount + extra);
    }
}
