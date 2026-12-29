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
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.entity.EntityTypeTest;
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
 * 3. 左键：消耗末影珍珠免伤瞬移，原地留末影仆从；下蹲左键：标记格子指引仆从；
 * 4. 右键：原版白色光束牵引 20 格内瞄准目标，每秒 4 伤，出 20 格结束；
 * 5. 下蹲右键：消耗末影之眼，原地召唤末影狂暴仆从；
 * 6. 场上最多 2 末影仆从 + 2 末影狂暴仆从。
 */
public final class EndermanStaffEvents {

    /** 携带者主动攻击过的生物：UUID -> 过期毫秒 */
    private static final Map<UUID, Map<UUID, Long>> OWNER_ENEMIES = new HashMap<>();
    /** 攻击过携带者的生物：UUID -> 过期毫秒 */
    private static final Map<UUID, Map<UUID, Long>> OWNER_AGGRESSORS = new HashMap<>();
    /** 每个玩家当前牵引的生物 UUID 集合 */
    private static final Map<UUID, Set<UUID>> PULLED = new HashMap<>();
    /** 标记位置：玩家 UUID -> 方块 */
    private static final Map<UUID, BlockPos> MARKS = new HashMap<>();

    private static final long GRUDGE_MS = 60_000L;
    private static final int MAX_SERVANTS = 2;
    private static final int MAX_FRENZIED_SERVANTS = 2;
    private static final double PULL_MAX_DISTANCE = 20.0D;
    private static final float PULL_DAMAGE_PER_SECOND = 4.0F;
    private static final int STAFF_COOLDOWN_TICKS = 10;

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
            // 任何情况下三类末影人都不能伤到携带者（即使发起过攻击也记录为仆从敌人）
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

    // ==================== 仇恨转移与敌人记录 ====================

    /** 权杖攻击目标：周围末影人把目标视为敌人，并记录到召唤者敌人表。 */
    public static boolean onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!isCarrier(player)) return false;
        Entity target = event.getTarget();
        if (!(target instanceof LivingEntity living) || living == player) return false;
        Level level = player.level();
        if (level.isClientSide()) return false;

        if (player.isShiftKeyDown()) {
            // 下蹲左键：标记瞄准格子并指引仆从，取消普通近战且不触发瞬移
            markAimedBlock(player, (ServerLevel) level);
            return true;
        }

        remember(OWNER_ENEMIES, player.getUUID(), living.getUUID());
        alertNearbyEndermen(player, living);
        tryPearlTeleport(player, (ServerLevel) level);
        return false;
    }

    /** 下蹲左键标记格子 / 左键空挥或点方块时释放末影珍珠。 */
    public static boolean onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (!isCarrier(player)) return false;
        if (player.level().isClientSide()) return false;

        if (player.isShiftKeyDown()) {
            markAimedBlock(player, (ServerLevel) player.level());
            event.setUseBlock(net.minecraftforge.common.util.Result.DENY);
            event.setUseItem(net.minecraftforge.common.util.Result.DENY);
            return true;
        }
        tryPearlTeleport(player, (ServerLevel) player.level());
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

    // ==================== 左键：末影珍珠免伤瞬移 + 原地留仆从 ====================

    private static void tryPearlTeleport(Player player, ServerLevel level) {
        if (player.getCooldowns().isOnCooldown(staffStack())) return;
        int count = player.getInventory().countItem(Items.ENDER_PEARL);
        if (count <= 0 && !player.isCreative()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("§b终焉末地权杖：需要末影珍珠"), true);
            return;
        }
        if (!player.isCreative()) consumeOne(player, Items.ENDER_PEARL);
        player.getCooldowns().addCooldown(staffStack(), STAFF_COOLDOWN_TICKS);

        EndermanStaffPearlEntity pearl = new EndermanStaffPearlEntity(
            EndReverie.ENDERMAN_STAFF_PEARL.get(), player, level, new ItemStack(Items.ENDER_PEARL));
        pearl.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.35F, 0.35F);
        level.addFreshEntity(pearl);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.9F, 0.9F);
    }

    // ==================== 下蹲左键：标记位置并指引仆从 ====================

    private static void markAimedBlock(Player player, ServerLevel level) {
        HitResult hit = player.pick(24.0F, 1.0F, false);
        BlockPos pos = hit.getType() == HitResult.Type.BLOCK
            ? BlockPos.containing(hit.getLocation()).immutable()
            : BlockPos.containing(player.getEyePosition().add(player.getViewVector(1.0F).scale(6.0D))).immutable();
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

    public static void onRightClick(Player player, Level level) {
        if (level.isClientSide() || !isCarrier(player)) return;
        if (player.getCooldowns().isOnCooldown(staffStack())) return;
        player.getCooldowns().addCooldown(staffStack(), STAFF_COOLDOWN_TICKS);

        ServerLevel serverLevel = (ServerLevel) level;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Set<UUID> pulled = PULLED.computeIfAbsent(player.getUUID(), k -> new HashSet<>());

        for (LivingEntity living : serverLevel.getEntitiesOfClass(LivingEntity.class,
            player.getBoundingBox().inflate(PULL_MAX_DISTANCE))) {
            if (living == player || living instanceof EndermanServantEntity || !living.isAlive()) continue;
            Vec3 to = living.getEyePosition().subtract(eye);
            double dist = to.length();
            if (dist > PULL_MAX_DISTANCE || dist < 0.5D) continue;
            if (to.normalize().dot(look) < 0.86D) continue;
            if (!player.hasLineOfSight(living)) continue;
            pulled.add(living.getUUID());
            living.setNoGravity(true);
            remember(OWNER_ENEMIES, player.getUUID(), living.getUUID());
            alertNearbyEndermen(player, living);
        }

        EndermanStaffBeamEntity beam = new EndermanStaffBeamEntity(
            serverLevel, player.getUUID(), player.getId());
        Vec3 start = player.getEyePosition();
        beam.setPos(start.x, start.y - 2.0D, start.z);
        serverLevel.addFreshEntity(beam);
        serverLevel.playSound(null, start.x, start.y, start.z,
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.2F);
    }

    // ==================== 下蹲右键：消耗末影之眼召唤狂暴仆从 ====================

    public static void onShiftRightClick(Player player, Level level) {
        if (level.isClientSide() || !isCarrier(player)) return;
        if (player.getCooldowns().isOnCooldown(staffStack())) return;
        ServerLevel serverLevel = (ServerLevel) level;

        int count = player.getInventory().countItem(Items.ENDER_EYE);
        if (count <= 0 && !player.isCreative()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("§b终焉末地权杖：需要末影之眼"), true);
            return;
        }
        if (!player.isCreative()) consumeOne(player, Items.ENDER_EYE);
        player.getCooldowns().addCooldown(staffStack(), STAFF_COOLDOWN_TICKS);

        if (!spawnServant(serverLevel, player.position(), player, true)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("§b终焉末地权杖：末影狂暴仆从已达上限（2）"), true);
        }
    }

    /** 在指定位置召唤仆从；普通/狂暴分别受 2 个上限约束。返回是否召唤成功。 */
    public static boolean spawnServant(ServerLevel level, Vec3 pos, Player owner, boolean frenzied) {
        List<? extends EndermanServantEntity> all = level.getEntities(
            EntityTypeTest.forClass(EndermanServantEntity.class), e -> true);
        long ordinary = all.stream().filter(e -> !(e instanceof FrenziedEndermanServantEntity)).count();
        long crazy = all.size() - ordinary;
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
        if (PULLED.isEmpty()) return;
        List<UUID> emptyOwners = new ArrayList<>();
        for (Map.Entry<UUID, Set<UUID>> entry : PULLED.entrySet()) {
            Player player = level.getPlayerByUUID(entry.getKey());
            Set<UUID> targets = entry.getValue();
            if (player == null || !isCarrier(player)) {
                emptyOwners.add(entry.getKey());
                continue;
            }
            Vec3 eye = player.getEyePosition();
            HitResult hit = player.pick(30.0F, 1.0F, false);
            Vec3 aim = hit.getType() == HitResult.Type.BLOCK
                ? hit.getLocation()
                : eye.add(player.getViewVector(1.0F).scale(10.0D));
            Vec3 feet = player.position();

            targets.removeIf(id -> {
                Entity found = level.getEntity(id);
                if (!(found instanceof LivingEntity living) || !living.isAlive()) return true;
                double dist = living.position().distanceTo(feet);
                // 牵引直到目标被推出 20 格以外才结束
                if (dist > PULL_MAX_DISTANCE) {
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

            // 每 20 tick 对仍被牵引的目标造成 4 点伤害
            if (level.getGameTime() % 20L == 0L) {
                DamageSource source = level.damageSources().magic();
                for (UUID id : targets) {
                    Entity found = level.getEntity(id);
                    if (found instanceof LivingEntity living && living.isAlive()) {
                        living.hurtServer(level, source, PULL_DAMAGE_PER_SECOND);
                    }
                }
            }
            if (targets.isEmpty()) emptyOwners.add(entry.getKey());
        }
        for (UUID owner : emptyOwners) PULLED.remove(owner);

        // 光束实体跟随持有者眼睛位置（减去 2 以对齐原版 submitCrystalBeams 的起点偏移）
        for (EndermanStaffBeamEntity beam : level.getEntities(
            EntityTypeTest.forClass(EndermanStaffBeamEntity.class), e -> true)) {
            Player player = beam.getOwnerId() == null ? null : level.getPlayerByUUID(beam.getOwnerId());
            if (player == null || !isCarrier(player)) {
                beam.discard();
                continue;
            }
            Vec3 eye = player.getEyePosition();
            beam.setPos(eye.x, eye.y - 2.0D, eye.z);
            if (!PULLED.containsKey(player.getUUID()) && beam.getAge() > 15) {
                beam.discard();
            }
        }
    }
}
