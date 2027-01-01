package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.mixin.ServerPlayerGameModeAccessor;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonChargePlayerPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.SpikeFeature;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

/**
 * 末影龙分阶段战斗机制（p1 / p2 以半血为界：血量 &gt; 50% 为 p1，&lt;= 50% 为 p2）：
 * <ul>
 *   <li>龙威（仅 p1）：每 20 tick 给附近（默认 32 格）的非创造/旁观玩家随机施加
 *       「虚弱 / 缓慢 / 脆化」1 级、持续 5 秒；附加时若玩家正在挖方块，会打断挖掘。</li>
 *   <li>龙牙（追击阶段：扫射 STRAFE_PLAYER 与俯冲 CHARGING_PLAYER）：每隔一段时间在最近玩家脚下
 *       先弹出小刺（预警），小刺收回后长出 3~9 格高的末地石刺；玩家距离黑曜石柱不超过 2 格时改为黑曜石刺。</li>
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
    /** 小刺存在时间（tick），收回后才长出真正的刺 */
    public static final int TEETH_WARN_TICKS = 8;
    public static final int TEETH_MIN_HEIGHT = 3;
    public static final int TEETH_MAX_HEIGHT = 9;
    /** 距离黑曜石柱中心不超过该格数时改为黑曜石刺 */
    public static final double TEETH_PILLAR_RANGE = 2.0D;
    /** 龙牙索敌半径 */
    private static final double TEETH_TARGET_RANGE = 64.0D;

    /** 小刺（预警）方块：末地石砖墙的细柱，视觉上像刚冒头的小尖刺 */
    private static final BlockState WARN_STATE = Blocks.END_STONE_BRICK_WALL.defaultBlockState();

    private static final List<PendingTooth> PENDING = new ArrayList<>();

    private DragonPhaseCombat() {}

    /** p2：血量不超过一半（半血（不含）以上为 p1） */
    public static boolean isSecondPhase(EnderDragon dragon) {
        return dragon.getHealth() <= dragon.getMaxHealth() * 0.5F;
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
    }

    // ==================== 龙威 ====================

    private static void applyDragonAura(EnderDragon dragon, ServerLevel level) {
        double radiusSq = AURA_RADIUS * AURA_RADIUS;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            if (player.distanceToSqr(dragon) > radiusSq) continue;

            Holder<MobEffect> effect = switch (level.random.nextInt(3)) {
                case 0 -> MobEffects.WEAKNESS;
                case 1 -> MobEffects.SLOWNESS;
                default -> EndReverie.BRITTLE.getHolder().orElseThrow();
            };
            player.addEffect(new MobEffectInstance(effect, AURA_DURATION_TICKS, AURA_AMPLIFIER));
            interruptMining(player);
        }
    }

    /** 若玩家此刻正在挖方块，打断并让客户端同步中断（客户端还会在收到 debuff 包时自己停手） */
    private static void interruptMining(ServerPlayer player) {
        ServerPlayerGameMode gameMode = player.gameMode;
        if (gameMode == null) return;
        ServerPlayerGameModeAccessor accessor = (ServerPlayerGameModeAccessor) gameMode;
        if (!accessor.endReverie$isDestroyingBlock()) return;
        BlockPos pos = accessor.endReverie$getDestroyPos();
        accessor.endReverie$setDestroyingBlock(false);
        accessor.endReverie$setHasDelayedDestroy(false);
        if (pos != null && player.level() instanceof ServerLevel level) {
            level.destroyBlockProgress(player.getId(), pos, -1);
            player.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        }
    }

    // ==================== 龙牙 ====================

    private static void plantTeeth(EnderDragon dragon, ServerLevel level) {
        ServerPlayer target = nearestTargetablePlayer(level, dragon.position(), TEETH_TARGET_RANGE);
        if (target == null) return;

        BlockPos base = target.blockPosition();
        boolean obsidian = nearObsidianPillar(level, target.getX(), target.getZ());

        // 小刺预警：脚下可替换才放
        BlockState prev = level.getBlockState(base);
        boolean warnPlaced = false;
        if (prev.isAir() || prev.canBeReplaced()) {
            level.setBlock(base, WARN_STATE, Block.UPDATE_ALL);
            warnPlaced = true;
        }
        level.playSound(null, base, SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 1.0F, 0.7F);

        int height = TEETH_MIN_HEIGHT + level.random.nextInt(TEETH_MAX_HEIGHT - TEETH_MIN_HEIGHT + 1);
        PENDING.add(new PendingTooth(level, base, prev, warnPlaced, obsidian, height,
            level.getGameTime() + TEETH_WARN_TICKS));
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
            if (tooth.level != serverLevel) continue;
            if (now < tooth.growAtTick) continue;
            it.remove();
            grow(tooth);
        }
    }

    private static void grow(PendingTooth tooth) {
        ServerLevel level = tooth.level;
        BlockState spike = tooth.obsidian ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.END_STONE.defaultBlockState();

        // 小刺收回
        if (tooth.warnPlaced && level.getBlockState(tooth.base).is(WARN_STATE.getBlock())) {
            if (tooth.previousState == null || !tooth.previousState.isAir()) {
                level.setBlock(tooth.base, tooth.previousState == null ? Blocks.AIR.defaultBlockState() : tooth.previousState,
                    Block.UPDATE_ALL);
            } else {
                level.setBlock(tooth.base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        boolean grown = false;
        for (int i = 0; i < tooth.height; i++) {
            BlockPos pos = tooth.base.above(i);
            BlockState state = level.getBlockState(pos);
            if (i > 0 && !(state.isAir() || state.canBeReplaced())) break;
            level.setBlock(pos, spike, Block.UPDATE_ALL);
            grown = true;
        }
        if (!grown) return;

        level.playSound(null, tooth.base, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.0F, 0.7F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, spike),
            tooth.base.getX() + 0.5D, tooth.base.getY() + 0.5D, tooth.base.getZ() + 0.5D,
            28, 0.3D, 0.6D, 0.3D, 0.08D);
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

    private static boolean nearObsidianPillar(ServerLevel level, double x, double z) {
        double rangeSq = TEETH_PILLAR_RANGE * TEETH_PILLAR_RANGE;
        for (SpikeFeature.EndSpike spike : SpikeFeature.getSpikesForLevel(level)) {
            double dx = x - (spike.getCenterX() + 0.5D);
            double dz = z - (spike.getCenterZ() + 0.5D);
            if (dx * dx + dz * dz <= rangeSq) return true;
        }
        return false;
    }

    private record PendingTooth(ServerLevel level, BlockPos base, BlockState previousState, boolean warnPlaced,
                                boolean obsidian, int height, long growAtTick) {}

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
