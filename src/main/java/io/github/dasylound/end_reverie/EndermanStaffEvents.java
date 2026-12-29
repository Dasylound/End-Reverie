package io.github.dasylound.end_reverie;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * 终焉末地权杖中枢：
 * 1. 手持免疫：仅主手或副手握着权杖时，三类末影人（末影人、狂暴末影人、末影守门人）永不攻击持有者；
 * 2. 权杖攻击目标时，周围末影人把该目标视为敌人；
 * 3. 左键：消耗末影珍珠免伤瞬移（3 秒可见冷却），原地留末影仆从；
 *    下蹲左键：瞄准方块则标记指引，瞄准空气则召回仆从并切换为跟随模式；
 * 4. 右键长按：末影能量波常驻不中断，从杖首沿准星方向连贯射出，把前方 20 格内生物持续往外推；
 *    准星精确命中的敌人会被「锁定」并吸附到光束前端，跟随准星所指方向移动（可抬升到空中，
 *    松手后自由落体吃摔落伤害），吸附/外推都禁止把目标推进方块里；
 *    光柱同时把沿线散落的掉落物吸向杖首并自动收进背包；
 *    每秒 5 伤，同时每秒为持有者回复 1 点生命，准星命中己方仆从时改为每秒为仆从回复 10 点；松手即止；
 * 5. 下蹲右键：消耗末影之眼，原地召唤末影狂暴仆从；
 * 6. 场上最多 2 末影仆从 + 2 末影狂暴仆从（两类分开计数，共 4 名）。
 */
public final class EndermanStaffEvents {

    /** 携带者主动攻击过的生物：UUID -> 过期毫秒 */
    private static final Map<UUID, Map<UUID, Long>> OWNER_ENEMIES = new HashMap<>();
    /** 攻击过携带者的生物：UUID -> 过期毫秒 */
    private static final Map<UUID, Map<UUID, Long>> OWNER_AGGRESSORS = new HashMap<>();
    /** 每个玩家当前被光束命中的生物 UUID 集合（外推目标 + 吸附锁定目标） */
    private static final Map<UUID, Set<UUID>> PULLED = new HashMap<>();
    /** 光束锁定目标：玩家 UUID -> 被准星精确命中的敌人；锁定后即便视角移开也持续跟随光束前端 */
    private static final Map<UUID, Set<UUID>> BEAM_LOCKED = new HashMap<>();
    /** 光束激活状态：玩家 UUID -> 最后一次心跳的游戏刻（长按期间持续续报，无寿命上限） */
    private static final Map<UUID, Long> BEAM_ACTIVE = new HashMap<>();
    /** 标记位置：玩家 UUID -> 方块 */
    private static final Map<UUID, BlockPos> MARKS = new HashMap<>();
    /** 施法冷却：玩家 UUID -> 可再次施法的游戏刻（与瞬移的物品冷却互不干扰） */
    private static final Map<UUID, Long> CAST_READY = new HashMap<>();

    private static final long GRUDGE_MS = 60_000L;
    private static final int MAX_SERVANTS = 2;
    private static final int MAX_FRENZIED_SERVANTS = 2;
    /** 光束作用半径（格）。 */
    private static final double BEAM_RANGE = 20.0D;
    /** 沿光束方向持续把命中的目标往外推的速度（完整保留垂直分量，抬枪即可把人送上天）。 */
    private static final double BEAM_PUSH_SPEED = 0.95D;
    /** 锁定目标向光束前端悬停点靠拢的速度上限。 */
    private static final double BEAM_HOLD_SPEED = 0.85D;
    /** 同时可被光束吸附锁定的敌人数。 */
    private static final int MAX_LOCKED_TARGETS = 4;
    /** 光束每秒伤害：5 点。 */
    private static final float BEAM_DAMAGE_PER_SECOND = 5.0F;
    /** 光束持续期间每秒为持有者回复 1 点生命。 */
    private static final float SELF_HEAL_PER_SECOND = 1.0F;
    /** 准星命中己方仆从时每秒为仆从回复 10 点生命，且不吃伤害、不被外推。 */
    private static final float SERVANT_HEAL_PER_SECOND = 10.0F;
    /** 每秒结算节拍：直接对齐全局游戏刻，不受光束状态重建影响。 */
    private static final long BEAM_TICK_INTERVAL = 20L;
    /** 命中锥的余弦阈值；准星精确命中的目标无视锥角强制入列。 */
    private static final double AIM_CONE_DOT = 0.90D;
    /** 光柱吸取掉落物：射程与横截面半径（贴着光柱才吸，远处收窄、近处略放宽）。 */
    private static final double ITEM_VACUUM_RANGE = EndermanStaffAim.RANGE;
    private static final double ITEM_VACUUM_RADIUS = 1.8D;
    /** 吸取速度：越靠近杖首越快（格/刻）。 */
    private static final double ITEM_VACUUM_MIN_SPEED = 0.45D;
    private static final double ITEM_VACUUM_MAX_SPEED = 1.35D;
    /** 左键瞬移冷却：3 秒 = 60 tick，走物品冷却组，客户端可见灰色遮罩。 */
    public static final int PEARL_COOLDOWN_TICKS = 60;
    private static final int CAST_COOLDOWN_TICKS = 10;
    /** 心跳宽限 3 秒：仅用于丢包/断线兜底，正常长按永不因超时收束。 */
    private static final long BEAM_HEARTBEAT_TIMEOUT = 60L;

    private EndermanStaffEvents() {}

    private static ItemStack staffStack() {
        return new ItemStack(EndReverie.ENDMAN_STAFF.get());
    }

    /** 手持判定：仅当终焉末地权杖握在主手或副手时为真；单纯放在背包/物品栏里不触发任何权杖能力。 */
    public static boolean isCarrier(Player player) {
        if (player == null) return false;
        return player.getMainHandItem().is(EndReverie.ENDMAN_STAFF.get())
            || player.getOffhandItem().is(EndReverie.ENDMAN_STAFF.get());
    }

    /** 三类免疫目标：原版末影人（含狂暴末影人）与末影守门人；不含己方仆从。 */
    public static boolean isImmuneSource(Entity attacker) {
        if (attacker instanceof EndermanServantEntity) return false;
        return attacker instanceof EnderMan || attacker instanceof EndPortalGuardianEntity;
    }

    /** 目标变更拦截：返回 true 表示取消，三类末影人绝不把携带者设为目标。 */
    public static boolean onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()) return false;
        if (!isImmuneSource(event.getEntity())) return false;
        if (!(event.getNewTarget() instanceof Player player)) return false;
        return isCarrier(player);
    }

    /** 攻击兜底：召唤者的任何伤害都打不到自己的仆从；手持权杖时三类末影人也不能伤到持有者。 */
    public static boolean onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()) return false;
        if (event.getEntity() instanceof EndermanServantEntity servant
            && servant.isDamageFromOwner(event.getSource())) return true;
        if (!(event.getEntity() instanceof Player player)) return false;
        if (!isCarrier(player)) return false;
        Entity source = event.getSource().getEntity();
        if (source instanceof LivingEntity living) {
            remember(OWNER_AGGRESSORS, player.getUUID(), living.getUUID());
        }
        return isImmuneSource(source);
    }

    /** 每 10 tick 强制清除三类末影人对携带者的已锁定目标，确保「不论什么情况」。 */
    private static void enforceImmunity(ServerLevel level) {
        for (EnderMan enderman : level.getEntitiesOfClass(EnderMan.class,
            expandedPlayersBox(level, 64.0D))) {
            if (enderman instanceof EndermanServantEntity) continue;
            if (enderman.getTarget() instanceof Player player && isCarrier(player)) {
                enderman.setTarget(null);
            }
        }
        for (EndPortalGuardianEntity guardian : level.getEntitiesOfClass(EndPortalGuardianEntity.class,
            expandedPlayersBox(level, 80.0D))) {
            if (guardian.getTarget() instanceof Player player && isCarrier(player)) {
                guardian.setTarget(null);
            }
        }
    }

    private static AABB expandedPlayersBox(ServerLevel level, double pad) {
        AABB box = null;
        for (Player player : level.getPlayers(p -> true)) {
            AABB one = player.getBoundingBox().inflate(pad);
            box = box == null ? one : box.minmax(one);
        }
        return box == null ? new AABB(0, level.getMinY(), 0, 0, level.getMaxY(), 0) : box;
    }

    // ==================== 输入分发 ====================

    /** 客户端按键包统一入口。 */
    public static void handleInput(ServerPlayer player, int mode) {
        if (player == null || player.level().isClientSide()) return;
        switch (mode) {
            case EndermanStaffNetwork.MODE_BEAM_START -> activateBeam(player, player.level());
            // 心跳既是续命，也是自愈：即便 START 包丢失，按住状态下光束也会被重新点亮
            case EndermanStaffNetwork.MODE_BEAM_HEARTBEAT -> activateBeam(player, player.level());
            case EndermanStaffNetwork.MODE_BEAM_STOP -> deactivateBeam(player.getUUID(), (ServerLevel) player.level());
            case EndermanStaffNetwork.MODE_LEFT_CLICK -> handleLeftClick(player);
            default -> { }
        }
    }

    private static void handleLeftClick(Player player) {
        if (!isCarrier(player) || player.level().isClientSide()) return;
        if (player.isShiftKeyDown()) {
            handleShiftLeft(player, (ServerLevel) player.level());
        } else {
            tryPearlTeleport(player, (ServerLevel) player.level());
        }
    }

    // ==================== 仇恨转移与敌人记录 ====================

    /** 权杖攻击目标：周围末影人把目标视为敌人，并记录到召唤者敌人表。 */
    public static boolean onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!isCarrier(player)) return false;
        Entity target = event.getTarget();
        if (!(target instanceof LivingEntity living) || living == player) return false;
        if (player.level().isClientSide()) return false;

        if (player.isShiftKeyDown()) {
            // 下蹲左键不产生近战；标记/召回由输入通道统一处理
            return true;
        }
        remember(OWNER_ENEMIES, player.getUUID(), living.getUUID());
        alertNearbyEndermen(player, living);
        return false;
    }

    /** 下蹲左键点方块时取消挖掘；技能统一由输入通道处理，避免重复触发。 */
    public static boolean onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (!isCarrier(player)) return false;
        if (player.level().isClientSide()) return false;
        if (player.isShiftKeyDown()) {
            event.setUseBlock(net.minecraftforge.common.util.Result.DENY);
            event.setUseItem(net.minecraftforge.common.util.Result.DENY);
            return true;
        }
        return false;
    }

    private static void alertNearbyEndermen(Player player, LivingEntity target) {
        AABB area = player.getBoundingBox().inflate(24.0D);
        for (EnderMan enderman : player.level().getEntitiesOfClass(EnderMan.class, area)) {
            if (enderman instanceof EndermanServantEntity) continue;
            if (enderman.isAlive() && !enderman.isPassenger()) enderman.setTarget(target);
        }
        for (EndPortalGuardianEntity guardian : player.level().getEntitiesOfClass(EndPortalGuardianEntity.class, area)) {
            if (guardian.isAlive()) guardian.setTarget(target);
        }
    }

    private static void consumeOne(Player player, net.minecraft.world.item.Item item) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(item)) {
                stack.shrink(1);
                return;
            }
        }
    }

    private static void remember(Map<UUID, Map<UUID, Long>> table, UUID owner, UUID target) {
        if (owner == null || target == null) return;
        table.computeIfAbsent(owner, k -> new HashMap<>()).put(target, System.currentTimeMillis());
    }

    /** 仆从目标判定：召唤者攻击过的生物，或攻击过召唤者的生物。 */
    public static boolean isOwnerEnemy(UUID ownerId, LivingEntity candidate) {
        if (ownerId == null || candidate == null) return false;
        long now = System.currentTimeMillis();
        Map<UUID, Long> enemies = OWNER_ENEMIES.get(ownerId);
        Long a = enemies == null ? null : enemies.get(candidate.getUUID());
        if (a != null && now - a <= GRUDGE_MS) return true;
        Map<UUID, Long> aggressors = OWNER_AGGRESSORS.get(ownerId);
        Long b = aggressors == null ? null : aggressors.get(candidate.getUUID());
        return b != null && now - b <= GRUDGE_MS;
    }

    private static void purgeExpired() {
        long now = System.currentTimeMillis();
        for (Map<UUID, Long> map : OWNER_ENEMIES.values()) map.values().removeIf(t -> now - t > GRUDGE_MS);
        for (Map<UUID, Long> map : OWNER_AGGRESSORS.values()) map.values().removeIf(t -> now - t > GRUDGE_MS);
    }

    private static boolean castReady(Player player) {
        return CAST_READY.getOrDefault(player.getUUID(), 0L) <= player.level().getGameTime();
    }

    private static void markCast(Player player) {
        CAST_READY.put(player.getUUID(), player.level().getGameTime() + CAST_COOLDOWN_TICKS);
    }

    // ==================== 左键：末影珍珠免伤瞬移 + 原地留仆从 ====================

    private static void tryPearlTeleport(Player player, ServerLevel level) {
        if (player.getCooldowns().isOnCooldown(staffStack())) return;
        int count = player.getInventory().countItem(Items.ENDER_PEARL);
        if (count <= 0 && !player.isCreative()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("§b终焉末地权杖：需要末影珍珠"), true);
            return;
        }
        if (!player.isCreative()) consumeOne(player, Items.ENDER_PEARL);
        // 3 秒物品冷却：ServerItemCooldowns.onCooldownStarted 会自动下发客户端显示遮罩
        player.getCooldowns().addCooldown(staffStack(), PEARL_COOLDOWN_TICKS);

        EndermanStaffPearlEntity pearl = new EndermanStaffPearlEntity(
            EndReverie.ENDERMAN_STAFF_PEARL.get(), player, level, new ItemStack(Items.ENDER_PEARL));
        pearl.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.35F, 0.35F);
        level.addFreshEntity(pearl);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.9F, 0.9F);
    }

    // ==================== 下蹲左键：标记指引 / 空挥召回 ====================

    /** 瞄准方块或实体 = 标记指引；瞄准空气 = 召回全部仆从到身边。 */
    private static void handleShiftLeft(Player player, ServerLevel level) {
        if (!castReady(player)) return;
        HitResult hit = player.pick(24.0F, 1.0F, false);
        BlockPos pos = null;
        if (hit.getType() == HitResult.Type.BLOCK) {
            pos = BlockPos.containing(hit.getLocation()).immutable();
        } else {
            // 视线上有实体时按实体所在格子标记，避免误判为「空气」
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getViewVector(1.0F);
            LivingEntity best = null;
            double bestDist = 25.0D;
            for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(24.0D))) {
                if (candidate == player || candidate instanceof EndermanServantEntity
                    || !candidate.isAlive()) continue;
                Vec3 to = candidate.getEyePosition().subtract(eye);
                double dist = to.length();
                if (dist > 24.0D || dist < 0.5D || dist >= bestDist) continue;
                if (to.normalize().dot(look) < 0.93D) continue;
                best = candidate;
                bestDist = dist;
            }
            if (best != null) pos = best.blockPosition().immutable();
        }
        if (pos == null) {
            recallServants(player, level);
        } else {
            markAimedBlock(player, level, pos);
        }
        markCast(player);
    }

    /** 下蹲左键对空气：取消标记、召回全部仆从到身边并切换为跟随模式。 */
    private static void recallServants(Player player, ServerLevel level) {
        UUID owner = player.getUUID();
        MARKS.remove(owner);
        int count = 0;
        // 全维度召回（getEntitiesOfClass 会连带匹配狂暴子类）：不受距离限制
        AABB wholeLevel = new AABB(-3.0E7, level.getMinY(), -3.0E7,
            3.0E7, level.getMaxY(), 3.0E7);
        for (EndermanServantEntity servant : level.getEntitiesOfClass(
            EndermanServantEntity.class, wholeLevel)) {
            if (!servant.isOwnedBy(owner)) continue;
            servant.setMarkPos(null);
            servant.setTarget(null);
            servant.setFollowing(true);
            servant.setPersistenceRequired();
            double angle = (count * Math.PI * 2.0D) / 4.0D;
            Vec3 pos = safeRecallPos(level, player, angle);
            servant.teleportTo(pos.x, pos.y, pos.z);
            servant.getNavigation().stop();
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, servant.getAuraColor()),
                pos.x, pos.y + 1.0D, pos.z, 18, 0.4D, 0.5D, 0.4D, 0.03D);
            count++;
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.4F);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
            "§b终焉末地权杖：已召回 " + count + " 名仆从，切换为跟随模式"), true);
    }

    /** 召回落点：在主人周围找可容纳末影人身高（3 格）的空位，避免卡进方块或掉进虚空。 */
    private static Vec3 safeRecallPos(ServerLevel level, Player player, double angle) {
        double x = player.getX() + Math.cos(angle) * 1.8D;
        double z = player.getZ() + Math.sin(angle) * 1.8D;
        BlockPos feet = BlockPos.containing(x, player.getY(), z);
        for (int up = 0; up < 5; up++) {
            BlockPos base = feet.above(up);
            if (!level.getBlockState(base).blocksMotion()
                && !level.getBlockState(base.above()).blocksMotion()
                && !level.getBlockState(base.above(2)).blocksMotion()) {
                return new Vec3(x, base.getY(), z);
            }
        }
        return new Vec3(x, player.getY(), z);
    }

    private static void markAimedBlock(Player player, ServerLevel level, BlockPos pos) {
        MARKS.put(player.getUUID(), pos);
        int guided = 0;
        for (EndermanServantEntity servant : level.getEntitiesOfClass(EndermanServantEntity.class,
            player.getBoundingBox().inflate(32.0D))) {
            if (servant.isOwnedBy(player.getUUID())) {
                servant.setFollowing(false);
                servant.setMarkPos(pos);
                guided++;
            }
        }
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
            "§b终焉末地权杖：已标记 " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                + "（指引 " + guided + " 名仆从）"), true);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x2E9BFF),
            pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D,
            24, 0.4D, 0.4D, 0.4D, 0.02D);
        level.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
            SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 0.7F, 1.3F);
    }

    // ==================== 右键：末影能量波外推 + 吸附锁定 ====================

    /** 权杖实际发射点：长矛前指时杖首的世界坐标（几何统一由 EndermanStaffAim 提供）。 */
    public static Vec3 weaponMuzzle(Player player, float partialTick) {
        return EndermanStaffAim.muzzle(player, partialTick);
    }

    public static Vec3 weaponMuzzle(Player player) {
        return weaponMuzzle(player, 1.0F);
    }

    /** 右键按下：激活光束（幂等，Item.use 与输入包都会调用）。 */
    public static void onRightClick(Player player, Level level) {
        activateBeam(player, level);
    }

    private static void activateBeam(Player player, Level level) {
        // 下蹲右键是召唤狂暴仆从，不能同时放出能量波
        if (level.isClientSide() || !isCarrier(player) || player.isShiftKeyDown()
            || !player.isAlive()) return;
        ServerLevel serverLevel = (ServerLevel) level;
        BEAM_ACTIVE.put(player.getUUID(), serverLevel.getGameTime());
        spawnBeamIfMissing(serverLevel, player);
    }

    /** 光束实体自愈：激活状态还在却丢了实体（重载、丢包、被清除）时立刻重建，保证光线常驻。 */
    private static void spawnBeamIfMissing(ServerLevel level, Player player) {
        for (EndermanStaffBeamEntity beam : level.getEntities(
            EntityTypeTest.forClass(EndermanStaffBeamEntity.class), e -> true)) {
            if (player.getUUID().equals(beam.getOwnerId())) return;
        }
        EndermanStaffBeamEntity beam = new EndermanStaffBeamEntity(
            level, player.getUUID(), player.getId());
        Vec3 muzzle = weaponMuzzle(player);
        // submitCrystalBeams 内部会 translate(0, 2, 0)，故实体位置下移 2 格让光柱从权杖发出
        beam.setPos(muzzle.x, muzzle.y - 2.0D, muzzle.z);
        level.addFreshEntity(beam);
        level.playSound(null, muzzle.x, muzzle.y, muzzle.z,
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.2F);
    }

    /** 右键松开：外推、吸附、光束立刻全部收束；被举高的目标恢复重力自由落体。 */
    private static void deactivateBeam(UUID owner, ServerLevel level) {
        BEAM_ACTIVE.remove(owner);
        Set<UUID> locked = BEAM_LOCKED.remove(owner);
        if (locked != null) {
            for (UUID id : locked) {
                Entity entity = level.getEntity(id);
                if (entity instanceof LivingEntity living) releaseTarget(living);
            }
        }
        Set<UUID> targets = PULLED.remove(owner);
        if (targets != null) {
            for (UUID id : targets) {
                Entity entity = level.getEntity(id);
                if (entity instanceof LivingEntity living) releaseTarget(living);
            }
        }
        for (EndermanStaffBeamEntity beam : level.getEntities(
            EntityTypeTest.forClass(EndermanStaffBeamEntity.class), e -> true)) {
            if (owner.equals(beam.getOwnerId())) beam.discard();
        }
    }

    /** 收束目标：恢复重力、清掉每秒伤害留下的无敌帧，保证抬升后的摔落伤害能正常结算。 */
    private static void releaseTarget(LivingEntity living) {
        living.setNoGravity(false);
        living.invulnerableTime = 0;
        living.hurtMarked = true;
    }

    /** 解除单个锁定（死亡 / 超距 / 切换目标）：立刻转为自由落体。 */
    private static void releaseLock(ServerLevel level, Set<UUID> locked, UUID id) {
        locked.remove(id);
        Entity found = level.getEntity(id);
        if (found instanceof LivingEntity living) releaseTarget(living);
    }

    // ==================== 下蹲右键：消耗末影之眼召唤狂暴仆从 ====================

    public static void onShiftRightClick(Player player, Level level) {
        if (level.isClientSide() || !isCarrier(player)) return;
        if (!castReady(player)) return;
        ServerLevel serverLevel = (ServerLevel) level;

        int count = player.getInventory().countItem(Items.ENDER_EYE);
        if (count <= 0 && !player.isCreative()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("§b终焉末地权杖：需要末影之眼"), true);
            return;
        }
        markCast(player);
        if (!spawnServant(serverLevel, player.position(), player, true)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§b终焉末地权杖：末影狂暴仆从已达上限（" + MAX_FRENZIED_SERVANTS + "）"), true);
            return;
        }
        if (!player.isCreative()) consumeOne(player, Items.ENDER_EYE);
    }

    /** 在指定位置召唤仆从；普通/狂暴分别受 2 个上限约束（合计最多 4 名）。 */
    public static boolean spawnServant(ServerLevel level, Vec3 pos, Player owner, boolean frenzied) {
        // 显式按两类查询，避免 EntityTypeTest 只匹配精确类型导致计数串味
        long ordinary = level.getEntitiesOfClass(EndermanServantEntity.class,
            new AABB(pos.x - 512, pos.y - 512, pos.z - 512, pos.x + 512, pos.y + 512, pos.z + 512))
            .stream().filter(e -> !(e instanceof FrenziedEndermanServantEntity)).count();
        long crazy = level.getEntitiesOfClass(FrenziedEndermanServantEntity.class,
            new AABB(pos.x - 512, pos.y - 512, pos.z - 512, pos.x + 512, pos.y + 512, pos.z + 512)).size();
        if (frenzied && crazy >= MAX_FRENZIED_SERVANTS) return false;
        if (!frenzied && ordinary >= MAX_SERVANTS) return false;

        EndermanServantEntity servant = frenzied
            ? new FrenziedEndermanServantEntity(EndReverie.FRENZIED_ENDMAN_SERVANT.get(), level)
            : new EndermanServantEntity(EndReverie.ENDMAN_SERVANT.get(), level);
        servant.setOwnerId(owner.getUUID());
        servant.setPos(pos.x, pos.y, pos.z);
        level.addFreshEntity(servant);
        BlockPos mark = MARKS.get(owner.getUUID());
        if (mark != null) servant.setMarkPos(mark);

        int color = servant.getAuraColor();
        level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, color),
            pos.x, pos.y + 1.0D, pos.z, 28, 0.7D, 0.7D, 0.7D, 0.05D);
        level.playSound(null, pos.x, pos.y, pos.z,
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 0.8F);
        return true;
    }

    // ==================== 每 tick：吸附/外推、伤害与每秒自愈、光束同步、免疫兜底 ====================

    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (!(event.level() instanceof ServerLevel level)) return;
        if (level.getGameTime() % 10L == 0L) {
            enforceImmunity(level);
            purgeExpired();
            showMarks(level);
        }
        updatePulls(level);
    }

    private static void showMarks(ServerLevel level) {
        for (Map.Entry<UUID, BlockPos> entry : MARKS.entrySet()) {
            Player player = level.getPlayerByUUID(entry.getKey());
            if (player == null || !isCarrier(player)) continue;
            BlockPos pos = entry.getValue();
            if (pos.distSqr(player.blockPosition()) > 48.0D * 48.0D) continue;
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x2E9BFF),
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                4, 0.15D, 0.15D, 0.15D, 0.01D);
        }
    }

    /** 吸附锚点：光束前端悬停点，逐段回退保证不落在实体方块里。 */
    private static Vec3 beamAnchor(ServerLevel level, Player player) {
        Vec3 look = player.getViewVector(1.0F);
        Vec3 point = EndermanStaffAim.holdPoint(player, 1.0F);
        for (int i = 0; i < 24; i++) {
            BlockPos feet = BlockPos.containing(point);
            if (!level.getBlockState(feet).blocksMotion()
                && !level.getBlockState(feet.above()).blocksMotion()) break;
            point = point.subtract(look.scale(0.5D));
        }
        return point;
    }

    /**
     * 防卡地：会撞进方块的速度改为「不向下钻」或「向上脱离」；
     * 已经嵌进方块的目标直接抬到最近的安全空位。允许任意升空，禁止入地。
     */
    private static Vec3 safeBeamVelocity(ServerLevel level, LivingEntity living, Vec3 desired) {
        AABB box = living.getBoundingBox();
        if (!level.noCollision(living, box)) {
            for (int up = 1; up <= 8; up++) {
                double lift = up * 0.5D;
                if (level.noCollision(living, box.move(0.0D, lift, 0.0D))) {
                    living.setPos(living.getX(), living.getY() + lift, living.getZ());
                    return new Vec3(0.0D, 0.2D, 0.0D);
                }
            }
            return Vec3.ZERO;
        }
        if (level.noCollision(living, box.move(desired))) return desired;
        Vec3 noDive = new Vec3(desired.x, Math.max(0.0D, desired.y), desired.z);
        if (level.noCollision(living, box.move(noDive))) return noDive;
        Vec3 lift = new Vec3(0.0D, Math.max(0.30D, Math.abs(desired.y)), 0.0D);
        if (level.noCollision(living, box.move(lift))) return lift;
        return Vec3.ZERO;
    }

    /** 把锁定目标牵引到光束前端；多个目标围绕锚点分散，避免挤成一团。 */
    private static void holdTarget(ServerLevel level, LivingEntity living, Vec3 anchor, int index) {
        double angle = index * Math.PI * 2.0D / MAX_LOCKED_TARGETS;
        Vec3 target = anchor.add(Math.cos(angle) * 0.9D, 0.0D, Math.sin(angle) * 0.9D);
        Vec3 delta = target.subtract(living.position());
        double len = delta.length();
        Vec3 desired = len > 0.12D
            ? delta.normalize().scale(Math.min(BEAM_HOLD_SPEED, 0.18D + len * 0.22D))
            : Vec3.ZERO;
        living.setNoGravity(true);
        living.setDeltaMovement(safeBeamVelocity(level, living, desired));
        living.hurtMarked = true;
    }

    /** 右键光束吸取掉落物：只吸光柱沿线、无方块遮挡的物品，沿光柱拉向杖首并解除拾取延迟。 */
    private static void updateItemVacuum(ServerLevel level, Player player, Vec3 muzzle, Vec3 look) {
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
            player.getBoundingBox().inflate(ITEM_VACUUM_RANGE));
        if (items.isEmpty()) return;
        for (ItemEntity item : items) {
            if (!item.isAlive()) continue;
            Vec3 pos = item.position().add(0.0D, 0.15D, 0.0D);
            double along = pos.subtract(muzzle).dot(look);
            if (along < 0.35D || along > ITEM_VACUUM_RANGE) continue;
            double lateral = pos.distanceTo(muzzle.add(look.scale(along)));
            double radius = ITEM_VACUUM_RADIUS + 0.4D * (1.0D - along / ITEM_VACUUM_RANGE);
            if (lateral > radius || !player.hasLineOfSight(item)) continue;
            double speed = ITEM_VACUUM_MAX_SPEED
                - (ITEM_VACUUM_MAX_SPEED - ITEM_VACUUM_MIN_SPEED) * (along / ITEM_VACUUM_RANGE);
            Vec3 toMuzzle = muzzle.subtract(pos);
            if (toMuzzle.lengthSqr() < 0.04D) continue;
            // 轻微抬升避免贴地摩擦；越靠近杖首越快，直接送进原版拾取范围
            item.setDeltaMovement(toMuzzle.normalize().scale(speed).add(0.0D, 0.08D, 0.0D));
            item.hurtMarked = true;
            if (item.hasPickUpDelay()) item.setPickUpDelay(0);
        }
    }

    private static void updatePulls(ServerLevel level) {
        long now = level.getGameTime();

        // 关键：LevelTickEvent 每个维度各触发一次。别的维度查不到该玩家 ≠ 玩家离线，
        // 若据此收束就会反复清空光束与每秒节拍（光束闪烁、伤害永远打不出来）。
        // 用全局在线表判定离线，只由玩家所在维度处理该玩家。
        List<UUID> expired = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : BEAM_ACTIVE.entrySet()) {
            ServerPlayer online = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (online == null || !isCarrier(online) || !online.isAlive()
                || now - entry.getValue() > BEAM_HEARTBEAT_TIMEOUT) {
                expired.add(entry.getKey());
            }
        }
        for (UUID owner : expired) deactivateBeam(owner, level);

        boolean secondTick = now % BEAM_TICK_INTERVAL == 0L;
        for (UUID owner : BEAM_ACTIVE.keySet()) {
            Player player = level.getPlayerByUUID(owner);
            if (player == null || player.level() != level) continue;
            spawnBeamIfMissing(level, player);

            Vec3 muzzle = weaponMuzzle(player);
            Vec3 look = player.getViewVector(1.0F);
            updateItemVacuum(level, player, muzzle, look);
            LivingEntity aimed = EndermanStaffAim.resolve(player, 1.0F).aimed();
            Vec3 anchor = beamAnchor(level, player);
            Set<UUID> previous = PULLED.getOrDefault(owner, java.util.Collections.emptySet());
            Set<UUID> locked = BEAM_LOCKED.computeIfAbsent(owner, k -> new HashSet<>());
            Set<UUID> hitIds = new HashSet<>();
            List<LivingEntity> hitEntities = new ArrayList<>();

            // 吸附锁定：准星精确命中的敌人被粘在光束前端，之后视角抬高/转移也持续跟随
            if (aimed != null && !(aimed instanceof EndermanServantEntity) && !(aimed instanceof Player)
                && aimed.isAlive() && aimed.position().distanceTo(player.position()) <= BEAM_RANGE + 4.0D
                && locked.size() < MAX_LOCKED_TARGETS && locked.add(aimed.getUUID())) {
                remember(OWNER_ENEMIES, owner, aimed.getUUID());
                alertNearbyEndermen(player, aimed);
                level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xC77BFF),
                    aimed.getX(), aimed.getY() + 1.0D, aimed.getZ(), 16, 0.35D, 0.6D, 0.35D, 0.02D);
                level.playSound(null, aimed.getX(), aimed.getY(), aimed.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.45F, 1.5F);
            }

            // 每 tick 重建命中集合：锁定目标走吸附，其余被照到的目标走外推
            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(BEAM_RANGE + 4.0D))) {
                if (living == player || living instanceof EndermanServantEntity || !living.isAlive()) continue;
                Vec3 to = living.getEyePosition().subtract(muzzle);
                double dist = to.length();
                if (dist > BEAM_RANGE + 4.0D || dist < 0.5D) continue;
                boolean isLocked = locked.contains(living.getUUID());
                boolean precise = living == aimed;
                if (!isLocked && !precise && (to.normalize().dot(look) < AIM_CONE_DOT
                    || !player.hasLineOfSight(living))) continue;
                hitIds.add(living.getUUID());
                hitEntities.add(living);
                if (!previous.contains(living.getUUID())) {
                    remember(OWNER_ENEMIES, owner, living.getUUID());
                    alertNearbyEndermen(player, living);
                }
                if (isLocked) continue;
                // 外推：完整保留垂直分量，抬枪即把人推上天；防卡地交给 safeBeamVelocity
                living.setDeltaMovement(safeBeamVelocity(level, living,
                    look.normalize().scale(BEAM_PUSH_SPEED)));
                living.hurtMarked = true;
            }

            // 吸附：锁定目标无重力悬停在光束前端，跟随准星所指方向移动（可举高后松手摔落）
            List<UUID> dropped = new ArrayList<>();
            int index = 0;
            for (UUID id : locked) {
                Entity found = level.getEntity(id);
                if (!(found instanceof LivingEntity living) || !living.isAlive()
                    || living.position().distanceTo(player.position()) > BEAM_RANGE + 8.0D) {
                    dropped.add(id);
                    continue;
                }
                if (hitIds.add(id)) hitEntities.add(living);
                holdTarget(level, living, anchor, index++);
            }
            for (UUID id : dropped) releaseLock(level, locked, id);

            // 离开光束且未被锁定的目标立刻自由落体；清无敌帧让摔落伤害能结算
            for (UUID id : previous) {
                if (hitIds.contains(id) || locked.contains(id)) continue;
                Entity found = level.getEntity(id);
                if (found instanceof LivingEntity living) releaseTarget(living);
            }
            PULLED.put(owner, hitIds);

            if (!secondTick) continue;
            // 长按攻击：每秒为持有者回复一点生命
            if (player.getHealth() < player.getMaxHealth()) {
                player.heal(SELF_HEAL_PER_SECOND);
                level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x2E9BFF),
                    muzzle.x, muzzle.y, muzzle.z, 3, 0.08D, 0.08D, 0.08D, 0.01D);
            }
            // 准星命中己方仆从：不伤害、不外推，改为每秒回复 10 点生命
            if (aimed instanceof EndermanServantEntity servant && servant.isOwnedBy(owner)) {
                servant.heal(SERVANT_HEAL_PER_SECOND);
                level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT,
                    servant.getAuraColor()), servant.getX(), servant.getY() + 1.0D, servant.getZ(),
                    10, 0.35D, 0.7D, 0.35D, 0.02D);
                level.playSound(null, servant.getX(), servant.getY(), servant.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.28F, 1.6F);
            }
            // 带玩家作为伤害来源：末影人不会因「无来源魔法」随机瞬移躲开
            DamageSource source = level.damageSources().indirectMagic(player, player);
            for (LivingEntity living : hitEntities) {
                boolean hurt = living.hurtServer(level, source, BEAM_DAMAGE_PER_SECOND);
                if (!hurt) {
                    // 无敌帧 / 特殊免疫兜底，保证每秒稳定 5 点
                    if (living.getHealth() <= BEAM_DAMAGE_PER_SECOND) {
                        living.hurtServer(level, level.damageSources().genericKill(), 1000.0F);
                    } else {
                        living.setHealth(living.getHealth() - BEAM_DAMAGE_PER_SECOND);
                    }
                }
            }
        }

        // 光束实体位置始终跟随杖首（原版光柱内部会 +2）
        for (EndermanStaffBeamEntity beam : level.getEntities(
            EntityTypeTest.forClass(EndermanStaffBeamEntity.class), e -> true)) {
            UUID owner = beam.getOwnerId();
            Player player = owner == null ? null : level.getPlayerByUUID(owner);
            if (player == null || !BEAM_ACTIVE.containsKey(owner) || !isCarrier(player)) {
                beam.discard();
                continue;
            }
            Vec3 muzzle = weaponMuzzle(player);
            beam.setPos(muzzle.x, muzzle.y - 2.0D, muzzle.z);
        }
    }
}
