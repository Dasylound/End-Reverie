package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 冰雪城堡与冰原皇冠相关的事件：
 * <ul>
 *   <li>宫殿防刷怪：自然生成/区块生成的生物若落在主宫殿内部则直接拒绝（灯光的 15 级亮度之外再加一道保险）；</li>
 *   <li>冰雪女皇击杀掉落：必定掉落冰原皇冠；</li>
 *   <li>冰原皇冠免疫所有冻伤：每 tick 清除「寒冷」与冻结值，并拦截一切冰冻来源的伤害；</li>
 *   <li>暴风雪驱动：每 tick 推进所有维度的暴风雪（见 {@link BlizzardRegistry}）；</li>
 *   <li>冰原皇冠召唤暴风雪：潜行 + 空手右键（空气走网络包，方块走 RightClickBlock），冷却 60 秒。</li>
 * </ul>
 */
public final class IceCastleGuardEvents {

    /** 冰雪城堡结构 ID（数据包注册，非 DeferredRegister） */
    private static final Identifier CASTLE_STRUCTURE_ID = EndReverie.id("ice_castle");

    /**
     * 主宫殿内部空腔（相对城堡模板原点的坐标，模板 NBT 实测：地板顶面 y=9，空气自 y=10 起；
     * 穹顶天花 y=40；内墙 x=25/63；正门内沿 z≈64，王座后墙 z≈108）。
     */
    public static final int PALACE_MIN_X = 26;
    public static final int PALACE_MAX_X = 62;
    public static final int PALACE_MIN_Y = 10;
    public static final int PALACE_MAX_Y = 39;
    public static final int PALACE_MIN_Z = 64;
    public static final int PALACE_MAX_Z = 107;

    /** 皇冠暴风雪冷却：60 秒 */
    public static final long BLIZZARD_COOLDOWN_TICKS = 1200L;

    /** 玩家 UUID → 下次可召唤暴风雪的游戏时刻 */
    private static final Map<UUID, Long> BLIZZARD_READY_AT = new HashMap<>();

    private IceCastleGuardEvents() {}

    // ==================== 宫殿防刷怪 ====================

    /**
     * 自然生成 / 区块生成检查：位置在主宫殿内部时拒绝生成。
     * 先用 canSeeSky 快速放行所有露天位置（自然刷怪绝大多数在露天），再按结构起点判断是否位于宫殿内。
     */
    public static void onPositionCheck(MobSpawnEvent.PositionCheck event) {
        EntitySpawnReason reason = event.getSpawnReason();
        if (reason != EntitySpawnReason.NATURAL && reason != EntitySpawnReason.CHUNK_GENERATION) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = BlockPos.containing(event.getX(), event.getY(), event.getZ());
        if (level.canSeeSky(pos)) {
            return;
        }
        if (isInsidePalace(level, pos)) {
            event.setResult(Result.DENY);
        }
    }

    /** 判断给定位置是否位于某座冰雪城堡的主宫殿内部 */
    public static boolean isInsidePalace(ServerLevel level, BlockPos pos) {
        // 只查已加载区块：getStructureWithPieceAt 会以 STRUCTURE_REFERENCES 取区块，
        // 对未加载区块在主线程调用会同步加载/生成区块，宁可放行也不阻塞服务端 tick。
        if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            return false;
        }
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos,
            holder -> holder.unwrapKey().map(key -> key.identifier().equals(CASTLE_STRUCTURE_ID)).orElse(false));
        if (start == null || !start.isValid()) {
            return false;
        }
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof IceCastlePiece) {
                BoundingBox box = piece.getBoundingBox();
                int rx = pos.getX() - box.minX();
                int ry = pos.getY() - box.minY();
                int rz = pos.getZ() - box.minZ();
                return rx >= PALACE_MIN_X && rx <= PALACE_MAX_X
                    && ry >= PALACE_MIN_Y && ry <= PALACE_MAX_Y
                    && rz >= PALACE_MIN_Z && rz <= PALACE_MAX_Z;
            }
        }
        return false;
    }

    /** 返回覆盖 pos 的冰雪城堡模板原点；不在城堡结构内或区块未加载时返回 null */
    private static BlockPos castleOriginAt(ServerLevel level, BlockPos pos) {
        if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            return null;
        }
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos,
            holder -> holder.unwrapKey().map(key -> key.identifier().equals(CASTLE_STRUCTURE_ID)).orElse(false));
        if (start == null || !start.isValid()) {
            return null;
        }
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof IceCastlePiece) {
                BoundingBox box = piece.getBoundingBox();
                return new BlockPos(box.minX(), box.minY(), box.minZ());
            }
        }
        return null;
    }

    // ==================== 击杀掉落 ====================

    /** 击败冰雪女皇必定掉落冰原皇冠 */
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !(victim instanceof IceQueenEntity)) {
            return;
        }
        event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY() + 0.5D, victim.getZ(),
            new ItemStack(EndReverie.ICE_CROWN.get())));
    }

    // ==================== 皇冠免疫寒冷 / 暴风雪驱动 ====================

    /**
     * 戴着冰原皇冠的玩家免疫所有冻伤：无条件清除「寒冷」效果与冻结值，
     * 因此细雪、水、雪块、暴风雪、冰系技能等任何来源都无法使其结霜或受到冰冻伤害。
     */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level().isClientSide() || !IceCrownItem.isWornBy(player)) {
            return;
        }
        EndReverie.COLD.getHolder().ifPresent(cold -> {
            if (player.hasEffect(cold)) {
                player.removeEffect(cold);
            }
        });
        if (player.getTicksFrozen() > 0) {
            player.setTicksFrozen(0);
        }
    }

    /**
     * 兜底：戴着冰原皇冠时取消一切「冰冻」类型伤害（原版冻伤、指令或其它模组的冻结伤害）。
     * Forge 1.21.11 的 CancellableEventBus 以 Predicate 返回值决定是否取消：返回 true = 取消事件，
     * 返回 false = 放行（不干涉）。未戴皇冠时必须返回 false，否则会取消全世界的所有伤害。
     */
    public static boolean onLivingAttack(LivingAttackEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !IceCrownItem.isWornBy(entity)) {
            return false;
        }
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.IS_FREEZING) || "freeze".equals(source.getMsgId())) {
            if (entity.getTicksFrozen() > 0) {
                entity.setTicksFrozen(0);
            }
            return true;
        }
        return false;
    }

    /** 旧存档补灯检查间隔：每 40 tick 看一次是否有玩家站在宫殿里 */
    private static int lightCheckTick = 0;

    /** 每 tick 推进各维度中生效的暴风雪；顺便为旧存档已生成的宫殿补齐新照明 */
    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        boolean checkLighting = ++lightCheckTick % 40 == 0;
        for (ServerLevel level : event.server().getAllLevels()) {
            BlizzardRegistry.tick(level);
            if (checkLighting) {
                for (ServerPlayer player : level.players()) {
                    BlockPos p = player.blockPosition();
                    BlockPos origin = castleOriginAt(level, p);
                    if (origin == null) {
                        continue;
                    }
                    // 旧存档：把已加载区块内残留的原版冰转为永冻冰（不阻塞、分批进行）
                    CastleIceProtection.retrofitLoaded(level, origin);
                    // 旧存档：给空房间补放奖励箱（翼殿房间在主宫殿包围盒之外，所以放在 isInsidePalace 判断之前）
                    IceCastleLoot.retrofit(level, origin);
                    if (isInsidePalace(level, p)) {
                        IcePalaceLighting.retrofit(level, origin);
                    }
                }
            }
        }
    }

    // ==================== 冰原皇冠：召唤暴风雪 ====================

    /** 客户端空手右键空气（潜行 + 戴冠 + 主手为空）→ 发包通知服务端 */
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        if (!event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !IceCrownItem.isWornBy(player)) {
            return;
        }
        IceCrownNetwork.sendToServer();
    }

    /** 服务端：潜行 + 空手右键方块 → 召唤暴风雪并吞掉本次右键（返回 true 取消事件） */
    public static boolean onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getHand() != InteractionHand.MAIN_HAND) {
            return false;
        }
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !IceCrownItem.isWornBy(player)) {
            return false;
        }
        if (!tryCastBlizzard(level, player)) {
            return false;
        }
        event.setUseBlock(Result.DENY);
        event.setUseItem(Result.DENY);
        return true;
    }

    /** 服务端收到客户端网络包 */
    public static boolean tryCastBlizzard(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        return tryCastBlizzard(level, player);
    }

    /**
     * 尝试以玩家为中心召唤一场暴风雪（半径 100 格，持续 30 秒）。要求：头戴冰原皇冠、主手为空。
     * 冷却中会提示剩余秒数并吞掉本次操作。返回 true 表示本次操作已被皇冠能力处理。
     */
    public static boolean tryCastBlizzard(ServerLevel level, Player player) {
        if (!IceCrownItem.isWornBy(player) || !player.getMainHandItem().isEmpty()) {
            return false;
        }
        long now = level.getGameTime();
        Long readyAt = BLIZZARD_READY_AT.get(player.getUUID());
        if (readyAt != null && now < readyAt) {
            long remainSeconds = (readyAt - now + 19L) / 20L;
            player.displayClientMessage(Component.translatable("message.end_reverie.blizzard.cooldown", remainSeconds)
                .withStyle(ChatFormatting.AQUA), true);
            return true;
        }
        BLIZZARD_READY_AT.put(player.getUUID(), now + BLIZZARD_COOLDOWN_TICKS);
        BlizzardRegistry.get(level).add(new BlizzardRegistry.Blizzard(
            player.getX(), player.getY(), player.getZ(), BlizzardRegistry.RADIUS,
            now + ColdEffect.DURATION_TICKS, player.getUUID()));
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.WEATHER_RAIN, SoundSource.PLAYERS, 0.8F, 0.6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.POWDER_SNOW_BREAK, SoundSource.PLAYERS, 1.0F, 0.5F);
        level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 3.0D, player.getZ(),
            80, 5.0D, 1.5D, 5.0D, 0.15D);
        player.displayClientMessage(Component.translatable("message.end_reverie.blizzard.cast")
            .withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    /** 供调试/其它系统查询：玩家是否在暴风雪冷却中 */
    public static boolean isOnBlizzardCooldown(Player player, long gameTime) {
        Long readyAt = BLIZZARD_READY_AT.get(player.getUUID());
        return readyAt != null && gameTime < readyAt;
    }
}
