package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 灾厄之子护符的服务端战斗结算：佩戴护符且空手时，短按左/右键释放无形斩击。
 *
 * <ul>
 *   <li><b>纵向斩击（右键）</b>：向前 20 格（长）× 1 格（宽）× 7 格（高）的竖直带状区域。
 *       准星对准地面方块时，以选中方块所在层为底向上 7 格，切掉前方 20×1×7 的地面并把范围内的生物一并击伤；
 *       准星对准生物时，沿前方 20×1×7 的通道贯穿所有生物（不会停在第一个目标）。</li>
 *   <li><b>横向斩击（左键）</b>：以准星命中点（生物或地面方块，最远 20 格）为中心的横向横扫，
 *       沿玩家朝向左右各 7 格（共 14 格宽）、前后各 1 格（共 2 格长）、高 2 格。
 *       对准地面方块时破坏 2×14×2 的地面并击伤范围内生物；对准生物时横扫其两侧 14 格内的所有生物。</li>
 *   <li><b>伤害</b>：(空手攻击力 + 1) × 5；空手攻击力取玩家当前攻击力属性（原版空手为 1，即 10 点）。</li>
 * </ul>
 * 斩击本身不产生任何粒子/拖尾，只播放轻量挥砍音效作为反馈。
 */
public final class CalamityAmuletCombat {

    /** 最远释放距离（格）。 */
    private static final double RANGE = 20.0D;
    /** 伤害倍率：(空手 + 1) × 5。 */
    private static final float DAMAGE_MULTIPLIER = 5.0F;
    private static final float DAMAGE_BONUS = 1.0F;

    // 纵向斩击：向前 20（长）× 1（宽，左右各 0.5）× 7（高）。
    private static final double V_LENGTH = 20.0D;
    private static final double V_HALF_WIDTH = 0.5D;
    private static final int V_HEIGHT = 7;

    // 横向斩击：沿朝向前后各 1（共 2 长）× 左右各 7（共 14 宽）× 高 2。
    private static final double H_HALF_WIDTH = 7.0D;
    private static final double H_HALF_DEPTH = 1.0D;
    private static final int H_HEIGHT = 2;

    /** 同一玩家的施放间隔（tick），防止连点刷伤害/刷方块。 */
    private static final long COOLDOWN_TICKS = 6L;
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    /** 服务端原版方块交互（useItemOn 返回 SUCCESS/CONSUME）的最近游戏时刻。 */
    private static final Map<UUID, Long> BLOCK_INTERACTION = new HashMap<>();

    private CalamityAmuletCombat() {}

    // ==================== 事件：取消原版左键攻击（左键横斩统一走输入包） ====================

    public static boolean onAttackEntity(AttackEntityEvent event) {
        return Accessories.canUseAmulet(event.getEntity());
    }

    public static boolean onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        return Accessories.canUseAmulet(event.getEntity());
    }

    /** 由 ServerPlayerGameModeUseItemOnMixin 在方块交互成功时调用。 */
    public static void markBlockInteraction(ServerPlayer player) {
        BLOCK_INTERACTION.put(player.getUUID(), player.level().getGameTime());
    }

    /** 同 tick 或相邻 tick 内原版方块交互成功，说明这次右键应归原版交互而非斩击。 */
    private static boolean hadRecentBlockInteraction(ServerPlayer player, long now) {
        Long at = BLOCK_INTERACTION.get(player.getUUID());
        return at != null && now - at <= 1L;
    }

    // ==================== 服务端入口 ====================

    /** 服务端收到客户端请求：校验条件、右键交互优先与冷却后结算一次斩击。 */
    public static void trySlash(ServerPlayer player, byte action) {
        if (!Accessories.canUseAmulet(player)) return;
        ServerLevel level = player.level();
        long now = level.getGameTime();
        // 右键交互优先：本 tick 或相邻 tick 内原版方块交互成功（useItemOn 返回 SUCCESS/CONSUME），
        // 说明这次右键应归原版交互而非斩击。与可交互实体（村民、展示框、船/矿车、坐骑等）的
        // 交互优先由客户端在发包前确定性判定（见 CalamityAmuletClient / AmuletInteractionGuard），
        // 服务端不再用自身射线重复判定——服务端视角与客户端准星存在偏差，且玩家附近的
        // 矿车/船/坐骑会误拦纵斩，导致准星对准生物时斩击被吞掉、生物不受伤害。
        if (action == AccessoryNetwork.ACTION_VERTICAL) {
            if (hadRecentBlockInteraction(player, now)) return;
        }
        UUID id = player.getUUID();
        Long ready = COOLDOWN.get(id);
        if (ready != null && now < ready) return;
        COOLDOWN.put(id, now + COOLDOWN_TICKS);

        // 水平朝向作为「前方」轴：抬头/低头不会让地面带状区域倾斜。
        Vec3 look = player.getLookAngle();
        Vec3 fwd = new Vec3(look.x, 0.0D, look.z);
        if (fwd.lengthSqr() < 1.0E-6D) {
            float yaw = player.getYRot() * ((float) Math.PI / 180.0F);
            fwd = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        fwd = fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0.0D, fwd.x);

        player.swing(InteractionHand.MAIN_HAND, true);
        if (action == AccessoryNetwork.ACTION_HORIZONTAL) {
            horizontalSlash(player, level, fwd, right);
        } else {
            verticalSlash(player, level, fwd, right);
        }
    }

    // ==================== 纵向斩击（右键，贯穿） ====================

    private static void verticalSlash(ServerPlayer player, ServerLevel level, Vec3 fwd, Vec3 right) {
        Aim aim = raycastAim(level, player);
        float damage = slashDamage(player);
        double px = player.getX();
        double pz = player.getZ();

        if (aim.entity == null && aim.blockPos != null) {
            // 准星对准地面/方块：以选中方块所在层为底，向前 20 格、宽 1 格、高 7 格切掉地面。
            int baseY = aim.blockPos.getY();
            Set<BlockPos> toBreak = new LinkedHashSet<>();
            // 沿中轴线每 0.25 格采样取所在列：轴向时正好 1 列宽，斜向时也保证是连续的 1 格宽走廊。
            for (double d = 0.25D; d <= V_LENGTH; d += 0.25D) {
                int bx = Mth.floor(px + fwd.x * d);
                int bz = Mth.floor(pz + fwd.z * d);
                for (int dy = 0; dy < V_HEIGHT; dy++) {
                    toBreak.add(new BlockPos(bx, baseY + dy, bz));
                }
            }
            breakBlocks(level, player, new ArrayList<>(toBreak));

            double minY = baseY;
            double maxY = baseY + V_HEIGHT;
            int reach = (int) Math.ceil(V_LENGTH + V_HALF_WIDTH) + 1;
            double minXe = px - reach - 1.0D;
            double maxXe = px + reach + 1.0D;
            double minZe = pz - reach - 1.0D;
            double maxZe = pz + reach + 1.0D;
            List<LivingEntity> candidates = collectEntities(level, player, minXe, minY - 2.0D, minZe, maxXe, maxY + 2.0D, maxZe);
            List<LivingEntity> hit = new ArrayList<>();
            for (LivingEntity e : candidates) {
                if (inBand(e, px, pz, fwd, right, 0.0D, V_LENGTH, -V_HALF_WIDTH, V_HALF_WIDTH, minY, maxY)) {
                    hit.add(e);
                }
            }
            damageEntities(level, player, hit, damage, AccessoryNetwork.ACTION_VERTICAL, fwd, right);
            level.playSound(null, px, player.getEyeY(), pz,
                SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.9F, 0.75F);
            return;
        }

        // 准星对准生物或空气：贯穿前方 20（长）× 1（宽）× 7（高）通道内的所有生物；准星直接对准的生物必定命中。
        double minY = player.getY();
        double maxY = player.getY() + V_HEIGHT;
        int reach = (int) Math.ceil(V_LENGTH + V_HALF_WIDTH) + 1;
        List<LivingEntity> candidates = collectEntities(level, player,
            px - reach - 1.0D, minY - 2.0D, pz - reach - 1.0D,
            px + reach + 1.0D, maxY + 2.0D, pz + reach + 1.0D);
        List<LivingEntity> hit = new ArrayList<>();
        for (LivingEntity e : candidates) {
            if (e == aim.entity
                || inBand(e, px, pz, fwd, right, 0.0D, V_LENGTH, -V_HALF_WIDTH, V_HALF_WIDTH, minY, maxY)) {
                hit.add(e);
            }
        }
        damageEntities(level, player, hit, damage, AccessoryNetwork.ACTION_VERTICAL, fwd, right);
        level.playSound(null, px, player.getEyeY(), pz,
            SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.9F, 0.75F);
    }

    // ==================== 横向斩击（左键，横扫） ====================

    private static void horizontalSlash(ServerPlayer player, ServerLevel level, Vec3 fwd, Vec3 right) {
        Aim aim = raycastAim(level, player);
        float damage = slashDamage(player);
        double px = player.getX();
        double pz = player.getZ();

        // 横扫中心：准星命中的生物 / 地面方块；都没命中时落在正前方 20 格处。
        double centerX;
        double centerY;
        double centerZ;
        if (aim.entity != null) {
            centerX = aim.entity.getX();
            centerY = aim.entity.getY();
            centerZ = aim.entity.getZ();
        } else if (aim.blockPos != null) {
            centerX = aim.blockPos.getX() + 0.5D;
            centerY = aim.blockPos.getY();
            centerZ = aim.blockPos.getZ() + 0.5D;
        } else {
            Vec3 end = player.getEyePosition().add(player.getLookAngle().scale(RANGE));
            centerX = end.x;
            centerY = end.y;
            centerZ = end.z;
        }
        double cdx = centerX - px;
        double cdz = centerZ - pz;
        double centerD = cdx * fwd.x + cdz * fwd.z;
        double centerS = cdx * right.x + cdz * right.z;
        double minD = Math.max(0.0D, centerD - H_HALF_DEPTH);
        double maxD = Math.max(minD + 0.01D, centerD + H_HALF_DEPTH);
        double minS = centerS - H_HALF_WIDTH;
        double maxS = centerS + H_HALF_WIDTH;

        if (aim.entity == null && aim.blockPos != null) {
            // 准星对准地面/方块：以选中方块为中心破坏 14（左右）× 2（前后）× 2（高）的地面。
            int baseY = aim.blockPos.getY();
            List<BlockPos> toBreak = new ArrayList<>();
            int reach = (int) Math.ceil(H_HALF_WIDTH + H_HALF_DEPTH) + 1;
            int minX = (int) Math.floor(centerX) - reach;
            int maxX = (int) Math.floor(centerX) + reach;
            int minZ = (int) Math.floor(centerZ) - reach;
            int maxZ = (int) Math.floor(centerZ) + reach;
            for (int bx = minX; bx <= maxX; bx++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    double dx = bx + 0.5D - px;
                    double dz = bz + 0.5D - pz;
                    double d = dx * fwd.x + dz * fwd.z;
                    double s = dx * right.x + dz * right.z;
                    if (d < minD || d > maxD) continue;
                    if (s < minS || s > maxS) continue;
                    for (int dy = 0; dy < H_HEIGHT; dy++) {
                        toBreak.add(new BlockPos(bx, baseY + dy, bz));
                    }
                }
            }
            breakBlocks(level, player, toBreak);
        }

        double minY = centerY;
        double maxY = centerY + H_HEIGHT + 1.0D;
        List<LivingEntity> candidates = collectEntities(level, player,
            centerX - H_HALF_WIDTH - 4.0D, minY - 2.0D, centerZ - H_HALF_WIDTH - 4.0D,
            centerX + H_HALF_WIDTH + 4.0D, maxY + 2.0D, centerZ + H_HALF_WIDTH + 4.0D);
        List<LivingEntity> hit = new ArrayList<>();
        for (LivingEntity e : candidates) {
            if (e == aim.entity || inBand(e, px, pz, fwd, right, minD, maxD, minS, maxS, minY, maxY)) {
                hit.add(e);
            }
        }
        damageEntities(level, player, hit, damage, AccessoryNetwork.ACTION_HORIZONTAL, fwd, right);
        level.playSound(null, px, player.getEyeY(), pz,
            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    // ==================== 通用工具 ====================

    private static final class Aim {
        LivingEntity entity;
        BlockPos blockPos;
    }

    /** 沿视线最远 20 格寻找准星目标：生物比方块更近时算命中生物，否则算命中方块。 */
    private static Aim raycastAim(ServerLevel level, ServerPlayer player) {
        Aim aim = new Aim();
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(RANGE));
        double blockDist = Double.MAX_VALUE;
        BlockHitResult blockHit = level.clip(new ClipContext(start, end,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            blockDist = blockHit.getLocation().distanceToSqr(start);
            aim.blockPos = blockHit.getBlockPos();
        }
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, player, start, end,
            new AABB(start, end).inflate(1.0D),
            e -> e instanceof LivingEntity living && living != player && living.isAlive()
                && !living.isSpectator() && e.isPickable(),
            0.3F);
        if (entityHit != null) {
            double entityDist = entityHit.getLocation().distanceToSqr(start);
            if (entityDist <= blockDist + 1.0E-4D && entityHit.getEntity() instanceof LivingEntity living) {
                aim.entity = living;
            }
        }
        return aim;
    }

    /** 当前空手攻击力（原版 1，含力量等加成）；伤害 = (空手 + 1) × 5。 */
    private static float slashDamage(ServerPlayer player) {
        double unarmed = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        return ((float) unarmed + DAMAGE_BONUS) * DAMAGE_MULTIPLIER;
    }

    /**
     * 判断生物是否落在以 (ox, oz) 为原点、fwd/right 为轴的带状区域内：
     * 前后范围 [minD, maxD]、左右范围 [minS, maxS]、高度范围 [minY, maxY]（按生物包围盒判断）。
     */
    private static boolean inBand(LivingEntity e, double ox, double oz, Vec3 fwd, Vec3 right,
                                  double minD, double maxD, double minS, double maxS,
                                  double minY, double maxY) {
        double dx = e.getX() - ox;
        double dz = e.getZ() - oz;
        double d = dx * fwd.x + dz * fwd.z;
        double s = dx * right.x + dz * right.z;
        double half = e.getBbWidth() * 0.5D + 0.1D;
        if (d + half < minD || d - half > maxD) return false;
        if (s + half < minS || s - half > maxS) return false;
        return e.getY() + e.getBbHeight() >= minY && e.getY() <= maxY;
    }

    private static List<LivingEntity> collectEntities(ServerLevel level, Player player,
                                                      double minX, double minY, double minZ,
                                                      double maxX, double maxY, double maxZ) {
        AABB box = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        return level.getEntitiesOfClass(LivingEntity.class, box,
            e -> e != player && e.isAlive() && !e.isSpectator());
    }

    private static void damageEntities(ServerLevel level, ServerPlayer player, List<LivingEntity> targets, float damage,
                                       byte action, Vec3 fwd, Vec3 right) {
        if (targets.isEmpty()) return;
        DamageSource source = level.damageSources().playerAttack(player);
        for (LivingEntity target : targets) {
            if (target == player || !target.isAlive()) continue;
            boolean hurt = target.hurtServer(level, source, damage);
            if (!hurt) continue;
            // 命中特效（横扫弧光 / 竖直气浪）；若这一击击杀目标，客户端改播「一分为二」死亡
            AccessoryNetwork.sendSlashFx(target, action, !target.isAlive(), fwd, right);
        }
    }

    /** 破坏区域内可破坏的方块：跳过空气/流体、不可破坏方块（硬度 < 0）、方块实体与受限区域。 */
    private static void breakBlocks(ServerLevel level, ServerPlayer player, List<BlockPos> positions) {
        if (positions.isEmpty()) return;
        GameType gameType = player.gameMode.getGameModeForPlayer();
        boolean drop = !player.hasInfiniteMaterials();
        for (BlockPos pos : positions) {
            if (!level.isInWorldBounds(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.liquid() || state.hasBlockEntity()) continue;
            if (state.getDestroySpeed(level, pos) < 0.0F) continue;
            if (!level.mayInteract(player, pos)) continue;
            if (player.blockActionRestricted(level, pos, gameType)) continue;
            level.destroyBlock(pos, drop, player);
        }
    }
}
