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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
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
 * 1. 携带免疫：三类末影人（末影人、狂暴末影人、末影守门人）永不攻击携带者；
 * 2. 权杖攻击目标时，周围末影人把该目标视为敌人；
 * 3. 左键：消耗末影珍珠免伤瞬移（3 秒可见冷却），原地留末影仆从；
 *    下蹲左键：瞄准方块则标记指引，瞄准空气则召回仆从到身边；
 * 4. 右键（持续按住）：末影能量波从权杖发出，牵引前方 20 格内生物，每秒 4 伤，松手即止；
 * 5. 下蹲右键：消耗末影之眼，原地召唤末影狂暴仆从；
 * 6. 场上最多 2 末影仆从 + 2 末影狂暴仆从（两类分开计数，共 4 名）。
 */
public final class EndermanStaffEvents {

    /** 携带者主动攻击过的生物：UUID -> 过期毫秒 */
    private static final Map<UUID, Map<UUID, Long>> OWNER_ENEMIES = new HashMap<>();
    /** 攻击过携带者的生物：UUID -> 过期毫秒 */
    private static final Map<UUID, Map<UUID, Long>> OWNER_AGGRESSORS = new HashMap<>();
    /** 每个玩家当前牵引的生物 UUID 集合 */
    private static final Map<UUID, Set<UUID>> PULLED = new HashMap<>();
    /** 每个玩家的牵引伤害计时（tick） */
    private static final Map<UUID, Integer> PULL_DAMAGE_TICK = new HashMap<>();
    /** 光束激活状态：玩家 UUID -> 最后一次心跳的游戏刻 */
    private static final Map<UUID, Long> BEAM_ACTIVE = new HashMap<>();
    /** 标记位置：玩家 UUID -> 方块 */
    private static final Map<UUID, BlockPos> MARKS = new HashMap<>();
    /** 施法冷却：玩家 UUID -> 可再次施法的游戏刻（与瞬移的物品冷却互不干扰） */
    private static final Map<UUID, Long> CAST_READY = new HashMap<>();

    private static final long GRUDGE_MS = 60_000L;
    private static final int MAX_SERVANTS = 2;
    private static final int MAX_FRENZIED_SERVANTS = 2;
    private static final double PULL_MAX_DISTANCE = 20.0D;
    private static final float PULL_DAMAGE_PER_SECOND = 4.0F;
    private static final int PULL_DAMAGE_INTERVAL = 20;
    /** 左键瞬移冷却：3 秒 = 60 tick，走物品冷却组，客户端可见灰色遮罩。 */
    public static final int PEARL_COOLDOWN_TICKS = 60;
    private static final int CAST_COOLDOWN_TICKS = 10;
    private static final long BEAM_HEARTBEAT_TIMEOUT = 12L;

    private EndermanStaffEvents() {}

    private static ItemStack staffStack() {
        return new ItemStack(EndReverie.ENDMAN_STAFF.get());
    }

    /** 身上（背包任意格或副手）携带终焉末地权杖即为真。 */
    public static boolean isCarrier(Player player) {
        if (player == null) return false;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(EndReverie.ENDMAN_STAFF.get())) return true;
        }
        return player.getOffhandItem().is(EndReverie.ENDMAN_STAFF.get());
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

    /** 攻击兜底：任何情况下三类末影人都不能伤到携带者；并记录谁攻击了携带者。 */
    public static boolean onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()) return false;
        Entity source = event.getSource().getEntity();
        if (event.getEntity() instanceof Player player) {
            if (source instanceof LivingEntity living) {
                remember(OWNER_AGGRESSORS, player.getUUID(), living.getUUID());
            }
            if (isCarrier(player) && isImmuneSource(source)) return true;
        }
        return false;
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
            case EndermanStaffNetwork.MODE_BEAM_HEARTBEAT -> {
                if (BEAM_ACTIVE.containsKey(player.getUUID())) {
                    BEAM_ACTIVE.put(player.getUUID(), player.level().getGameTime());
                }
            }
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

    /** 下蹲左键对空气：取消标记并把所有属于自己的仆从召回身边。 */
    private static void recallServants(Player player, ServerLevel level) {
        UUID owner = player.getUUID();
        MARKS.remove(owner);
        int count = 0;
        for (EndermanServantEntity servant : level.getEntitiesOfClass(EndermanServantEntity.class,
            player.getBoundingBox().inflate(128.0D))) {
            if (!servant.isOwnedBy(owner)) continue;
            servant.setMarkPos(null);
            servant.setTarget(null);
            double angle = (count * Math.PI * 2.0D) / 4.0D;
            double x = player.getX() + Math.cos(angle) * 1.6D;
            double z = player.getZ() + Math.sin(angle) * 1.6D;
            servant.teleportTo(x, player.getY(), z);
            servant.getNavigation().stop();
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, servant.getAuraColor()),
                x, player.getY() + 1.0D, z, 18, 0.4D, 0.5D, 0.4D, 0.03D);
            count++;
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.4F);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
            "§b终焉末地权杖：已召回 " + count + " 名仆从"), true);
    }

    private static void markAimedBlock(Player player, ServerLevel level, BlockPos pos) {
        MARKS.put(player.getUUID(), pos);
        int guided = 0;
        for (EndermanServantEntity servant : level.getEntitiesOfClass(EndermanServantEntity.class,
            player.getBoundingBox().inflate(32.0D))) {
            if (servant.isOwnedBy(player.getUUID())) {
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

    // ==================== 右键：末影能量波牵引 ====================

    /** 权杖实际发射点：主手侧前方、略低于眼睛，随视角与主手方向变化。 */
    public static Vec3 weaponMuzzle(Player player, float partialTick) {
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getViewVector(partialTick);
        Vec3 rawRight = look.cross(new Vec3(0.0D, 1.0D, 0.0D));
        Vec3 right = rawRight.lengthSqr() < 1.0E-6D ? new Vec3(1.0D, 0.0D, 0.0D) : rawRight.normalize();
        double side = player.getMainArm() == HumanoidArm.RIGHT ? 0.42D : -0.42D;
        return eye.add(look.scale(0.55D)).add(right.scale(side)).add(0.0D, -0.62D, 0.0D);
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
        if (level.isClientSide() || !isCarrier(player) || player.isShiftKeyDown()) return;
        ServerLevel serverLevel = (ServerLevel) level;
        BEAM_ACTIVE.put(player.getUUID(), serverLevel.getGameTime());

        // 复用已有光束实体，避免重复创建
        for (EndermanStaffBeamEntity beam : serverLevel.getEntities(
            EntityTypeTest.forClass(EndermanStaffBeamEntity.class), e -> true)) {
            if (player.getUUID().equals(beam.getOwnerId())) return;
        }
        EndermanStaffBeamEntity beam = new EndermanStaffBeamEntity(
            serverLevel, player.getUUID(), player.getId());
        Vec3 muzzle = weaponMuzzle(player);
        // submitCrystalBeams 内部会 translate(0, 2, 0)，故实体位置下移 2 格让光柱从权杖发出
        beam.setPos(muzzle.x, muzzle.y - 2.0D, muzzle.z);
        serverLevel.addFreshEntity(beam);
        serverLevel.playSound(null, muzzle.x, muzzle.y, muzzle.z,
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.2F);
    }

    /** 右键松开：牵引、重力与光束立刻全部收束。 */
    private static void deactivateBeam(UUID owner, ServerLevel level) {
        BEAM_ACTIVE.remove(owner);
        PULL_DAMAGE_TICK.remove(owner);
        Set<UUID> targets = PULLED.remove(owner);
        if (targets != null) {
            for (UUID id : targets) {
                Entity entity = level.getEntity(id);
                if (entity instanceof LivingEntity living) living.setNoGravity(false);
            }
        }
        for (EndermanStaffBeamEntity beam : level.getEntities(
            EntityTypeTest.forClass(EndermanStaffBeamEntity.class), e -> true)) {
            if (owner.equals(beam.getOwnerId())) beam.discard();
        }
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

    // ==================== 每 tick：牵引、光束同步、免疫兜底 ====================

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

    private static void updatePulls(ServerLevel level) {
        long now = level.getGameTime();

        // 光束激活者：心跳超时 / 失去权杖 / 离线都立刻收束
        List<UUID> expired = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : BEAM_ACTIVE.entrySet()) {
            Player player = level.getPlayerByUUID(entry.getKey());
            if (player == null || !isCarrier(player)
                || now - entry.getValue() > BEAM_HEARTBEAT_TIMEOUT) {
                expired.add(entry.getKey());
            }
        }
        for (UUID owner : expired) deactivateBeam(owner, level);

        // 每 tick 扫描准星前方目标，保证「光线有伤害」且瞄准哪里就牵引到哪里
        for (UUID owner : BEAM_ACTIVE.keySet()) {
            Player player = level.getPlayerByUUID(owner);
            if (player == null) continue;
            Vec3 muzzle = weaponMuzzle(player);
            Vec3 look = player.getViewVector(1.0F);
            Set<UUID> targets = PULLED.computeIfAbsent(owner, k -> new HashSet<>());

            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(PULL_MAX_DISTANCE))) {
                if (living == player || living instanceof EndermanServantEntity || !living.isAlive()) continue;
                Vec3 to = living.getEyePosition().subtract(muzzle);
                double dist = to.length();
                if (dist > PULL_MAX_DISTANCE || dist < 0.5D) continue;
                if (to.normalize().dot(look) < 0.80D) continue;
                if (!player.hasLineOfSight(living)) continue;
                if (targets.add(living.getUUID())) {
                    living.setNoGravity(true);
                    remember(OWNER_ENEMIES, owner, living.getUUID());
                    alertNearbyEndermen(player, living);
                }
            }

            HitResult hit = player.pick(30.0F, 1.0F, false);
            Vec3 aim = hit.getType() == HitResult.Type.BLOCK
                ? hit.getLocation()
                : player.getEyePosition().add(look.scale(10.0D));
            Vec3 feet = player.position();

            targets.removeIf(id -> {
                Entity found = level.getEntity(id);
                if (!(found instanceof LivingEntity living) || !living.isAlive()) return true;
                // 牵引直到目标被推出 20 格以外才结束
                if (living.position().distanceTo(feet) > PULL_MAX_DISTANCE) {
                    living.setNoGravity(false);
                    return true;
                }
                Vec3 dir = aim.subtract(living.position());
                double len = dir.length();
                if (len > 0.35D) {
                    living.setDeltaMovement(dir.normalize().scale(Math.min(1.2D, 0.28D + len * 0.06D)));
                }
                return false;
            });

            int tick = PULL_DAMAGE_TICK.merge(owner, 1, Integer::sum);
            if (tick >= PULL_DAMAGE_INTERVAL) {
                PULL_DAMAGE_TICK.put(owner, 0);
                // 带玩家作为伤害来源：末影人不会因「无来源魔法」随机瞬移躲开
                DamageSource source = level.damageSources().indirectMagic(player, player);
                for (UUID id : targets) {
                    Entity found = level.getEntity(id);
                    if (!(found instanceof LivingEntity living) || !living.isAlive()) continue;
                    boolean hurt = living.hurtServer(level, source, PULL_DAMAGE_PER_SECOND);
                    if (!hurt) {
                        // 无敌帧 / 特殊免疫兜底，保证每秒稳定 4 点
                        if (living.getHealth() <= PULL_DAMAGE_PER_SECOND) {
                            living.hurtServer(level, level.damageSources().genericKill(), 1000.0F);
                        } else {
                            living.setHealth(living.getHealth() - PULL_DAMAGE_PER_SECOND);
                        }
                    }
                }
            }
        }

        // 光束实体位置始终跟随权杖发射点（原版光柱内部会 +2）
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
