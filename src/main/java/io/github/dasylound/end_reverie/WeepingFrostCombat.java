package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 「恸哭吧，霜天中的小世界。」的全部服务端战斗逻辑。
 *
 * <p>伤害倍率统一以「空手攻击力」为基准（{@code ATTACK_DAMAGE} 属性的基础值，原版为 1）。
 * 冰锥、下落雪块、蓄力冻结的方块写入都走服务端主线程；所有需要临时改写的方块都先记录
 * 原状态，到期后逐 tick 分批恢复（只恢复仍是冰类的格子，不覆盖玩家后来放下的方块）。
 */
public final class WeepingFrostCombat {
    /** 周围 70 格内冰/蓝冰数量达到该值视为「大量冰」→ 技能强化。 */
    public static final int AMBIENT_RADIUS = 70;
    public static final int AMBIENT_THRESHOLD = 2000;
    /** 冰锥从生成到消失（方块恢复原状）的 tick 数。 */
    private static final int CONE_LIFETIME = 140;
    private static final int FREEZE_RADIUS = 70;
    /** 蓄力冻结后多少 tick 自动解冻恢复。 */
    private static final int FREEZE_LIFETIME = 600;
    private static final int FREEZE_FILL_PER_TICK = 1200;
    private static final int RESTORE_PER_TICK = 800;
    /** 右键攻击冷却 6 秒（与 {@link WeepingFrostItem#USE_COOLDOWN_TICKS} 保持一致）。 */
    private static final int CONE_COOLDOWN = WeepingFrostItem.USE_COOLDOWN_TICKS;
    private static final int CLICK_COOLDOWN = 6;
    private static final int FREEZE_COOLDOWN = WeepingFrostItem.USE_COOLDOWN_TICKS;
    /** 冰锥数量：常态 8 枚，强化 11 枚（更密集，铺成一片冰刺带）。 */
    private static final int CONE_COUNT = 8;
    private static final int CONE_COUNT_ENHANCED = 11;
    /** 冰锥横向错开距离（格，沿视线方向的垂直方向），按施放顺序循环取用：相邻冰锥几乎贴在一起。 */
    private static final double[] CONE_LATERAL = {0.0D, 3.2D, -3.2D, 1.6D, -1.6D, 4.8D, -4.8D, 3.2D, -3.2D, 1.6D, -1.6D};
    private static final String DAMAGE_ID = "weeping_frost";
    private static final DustParticleOptions FROST_DUST = new DustParticleOptions(0x9FE8FF, 1.0F);

    private static final Map<ServerLevel, LevelState> STATES = new WeakHashMap<>();

    private static final class SavedBlock {
        final BlockPos pos;
        final BlockState prev;

        SavedBlock(BlockPos pos, BlockState prev) {
            this.pos = pos;
            this.prev = prev;
        }
    }

    private static final class Restoration {
        final long dueTick;
        final List<SavedBlock> blocks = new ArrayList<>();
        int cursor;

        Restoration(long dueTick) {
            this.dueTick = dueTick;
        }
    }

    private static final class FreezeFill {
        final List<BlockPos> positions;
        final Restoration restoration;
        int cursor;

        FreezeFill(List<BlockPos> positions, Restoration restoration) {
            this.positions = positions;
            this.restoration = restoration;
        }
    }

    private static final class ActiveCone {
        final AABB box;
        final UUID owner;
        final float damage;
        final long expire;
        final Set<UUID> hit = new HashSet<>();

        ActiveCone(AABB box, UUID owner, float damage, long expire) {
            this.box = box;
            this.owner = owner;
            this.damage = damage;
            this.expire = expire;
        }
    }

    private static final class LevelState {
        final List<Restoration> restorations = new ArrayList<>();
        final List<FreezeFill> fills = new ArrayList<>();
        final List<ActiveCone> cones = new ArrayList<>();
        /** 冷却与蓄力判定均按「世界 + 玩家」记录，避免切换存档后旧世界的时间戳把新世界的技能卡住。 */
        final Map<UUID, Long> coneReady = new HashMap<>();
        final Map<UUID, Long> clickReady = new HashMap<>();
        final Map<UUID, Long> freezeReady = new HashMap<>();
        /** 本次按住右键是否已经结算过蓄力冻结（每按住一次只触发一次）。 */
        final Set<UUID> chargeHandled = new HashSet<>();
    }

    private WeepingFrostCombat() {
    }

    private static LevelState state(ServerLevel level) {
        return STATES.computeIfAbsent(level, k -> new LevelState());
    }

    // ==================== 右键：冰锥 + 蓄力冻结 ====================

    /**
     * 右键按下的那一 tick（物品 use 里调用）：若冰锥冷却已到立即施放冰锥；
     * 无论冰锥是否在冷却，玩家的「蓄力使用」状态都已开始计时，按住满 1.5 秒仍可触发冻结。
     */
    public static void onUse(ServerPlayer player, ItemStack stack) {
        ServerLevel level = player.level();
        long now = level.getGameTime();
        LevelState st = state(level);
        UUID id = player.getUUID();
        // 冰锥与冻结各自独立冷却，且不用原版物品冷却：原版冷却会让服务端直接拒绝 useItem，
        // 导致冷却期间按住右键根本进不了蓄力状态（长按冻结因此「没触发」）。
        Long ready = st.coneReady.get(id);
        if (ready != null && now < ready) {
            return;
        }
        boolean enhanced = isFrozenField(level, player);
        castIceCones(player, level, enhanced, now);
        st.coneReady.put(id, now + CONE_COOLDOWN);
        consumeDurability(player, 1);
        player.swing(InteractionHand.MAIN_HAND);
    }

    /**
     * 每 tick 检查右键按住是否满 1.5 秒：满则触发一次 70 格世界冻结。
     * 用「已满阈值 + 每次按住只结算一次」而不是恰好等于 30 tick，避免个别 tick 被跳过就永久错过触发。
     */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer player)) {
            return;
        }
        LevelState st = state(player.level());
        UUID id = player.getUUID();
        if (!player.isUsingItem()) {
            st.chargeHandled.remove(id);
            return;
        }
        ItemStack using = player.getUseItem();
        if (!(using.getItem() instanceof WeepingFrostItem)) {
            st.chargeHandled.remove(id);
            return;
        }
        int elapsed = using.getUseDuration(player) - player.getUseItemRemainingTicks();
        if (elapsed >= WeepingFrostItem.CHARGE_TICKS && st.chargeHandled.add(id)) {
            castFreezeField(player);
        }
    }

    private static void castIceCones(ServerPlayer player, ServerLevel level, boolean enhanced, long now) {
        int count = enhanced ? CONE_COUNT_ENHANCED : CONE_COUNT;
        double range = enhanced ? 56.0D : 40.0D;
        float damage = emptyHandDamage(player) * (enhanced ? 12.0F : 8.0F);

        Vec3 look = player.getLookAngle();
        double hx = look.x;
        double hz = look.z;
        double hl = Math.sqrt(hx * hx + hz * hz);
        if (hl < 1.0E-3D) {
            float yaw = player.getYRot() * ((float) Math.PI / 180.0F);
            hx = -Mth.sin(yaw);
            hz = Mth.cos(yaw);
            hl = 1.0D;
        }
        hx /= hl;
        hz /= hl;
        double px = -hz;
        double pz = hx;

        LevelState st = state(level);
        Restoration restoration = new Restoration(now + CONE_LIFETIME);
        st.restorations.add(restoration);
        // 冰锥从近到远排开：首枚紧贴身前，末枚落在射程末端；数量变多后纵向间距也更密
        double firstDist = 5.5D;
        double lastDist = Math.max(firstDist + 4.0D, range - 2.5D);
        for (int i = 0; i < count; i++) {
            double frac = (double) i / (double) (count - 1);
            double dist = firstDist + (lastDist - firstDist) * frac;
            double lateral = CONE_LATERAL[i % CONE_LATERAL.length];
            double x = player.getX() + hx * dist + px * lateral;
            double z = player.getZ() + hz * dist + pz * lateral;
            int bx = Mth.floor(x);
            int bz = Mth.floor(z);
            // 只落在已加载的区块，避免在主线程同步加载远处区块
            if (!level.hasChunk(bx >> 4, bz >> 4)) {
                continue;
            }
            int by = findSurfaceY(level, bx, bz, Mth.floor(player.getY()));
            placeCone(level, st, restoration, new BlockPos(bx, by, bz), i, player, damage, now);
        }
    }

    /** 从参考高度附近向下找地表：返回第一个实体方块上方一格（可放冰锥的地面）。 */
    private static int findSurfaceY(ServerLevel level, int x, int z, int refY) {
        int top = Math.min(level.getMaxY() - 1, refY + 6);
        int bottom = Math.max(level.getMinY(), refY - 30);
        for (int y = top; y >= bottom; y--) {
            BlockState s = level.getBlockState(new BlockPos(x, y, z));
            if (s.liquid() || s.canBeReplaced()) {
                continue;
            }
            if (s.blocksMotion()) {
                return y + 1;
            }
        }
        return refY;
    }

    /**
     * 在 base 处生成一簇冰锥：3×3 范围内的 9 根 1×1 冰柱，中心最高（5~6 格），
     * 四正方向 3~4 格，四角 1~2 格，整体呈聚拢的冰刺簇（参考截图里的蓝冰柱造型）。
     * 每次施放按 index 旋转 90° 并做轻微高度扰动，避免所有冰锥一模一样。
     */
    private static void placeCone(ServerLevel level, LevelState st, Restoration restoration, BlockPos base,
                                  int index, ServerPlayer owner, float damage, long now) {
        BlockState blue = Blocks.BLUE_ICE.defaultBlockState();
        BlockState packed = Blocks.PACKED_ICE.defaultBlockState();
        BlockState glacier = EndReverie.CASTLE_ICE.get().defaultBlockState();
        int rot = index & 3;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        boolean any = false;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int h = coneHeight(rot, dx, dz, base);
                if (h <= 0) {
                    continue;
                }
                for (int y = 0; y < h; y++) {
                    BlockPos pos = base.offset(dx, y, dz);
                    BlockState cur = level.getBlockState(pos);
                    if (!canOverwrite(cur)) {
                        break;
                    }
                    long mixed = mix(pos.asLong() * 0x9E3779B97F4A7C15L + level.getSeed());
                    int pick = (int) Math.floorMod(mixed, 100);
                    BlockState target;
                    if (pick < 72) {
                        target = blue;
                    } else if (pick < 92) {
                        target = packed;
                    } else {
                        target = glacier;
                    }
                    restoration.blocks.add(new SavedBlock(pos.immutable(), cur));
                    level.setBlock(pos, target, 3);
                    minX = Math.min(minX, pos.getX());
                    minY = Math.min(minY, pos.getY());
                    minZ = Math.min(minZ, pos.getZ());
                    maxX = Math.max(maxX, pos.getX());
                    maxY = Math.max(maxY, pos.getY());
                    maxZ = Math.max(maxZ, pos.getZ());
                    any = true;
                }
            }
        }
        if (any) {
            AABB box = new AABB(minX - 0.05D, minY - 0.05D, minZ - 0.05D,
                maxX + 1.05D, maxY + 1.05D, maxZ + 1.05D);
            st.cones.add(new ActiveCone(box, owner.getUUID(), damage, now + CONE_LIFETIME));
            level.sendParticles(ParticleTypes.SNOWFLAKE, base.getX() + 0.5D, base.getY() + 1.0D, base.getZ() + 0.5D,
                24, 0.9D, 1.2D, 0.9D, 0.04D);
            level.playSound(null, base.getX() + 0.5D, base.getY() + 0.5D, base.getZ() + 0.5D,
                SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 0.9F, 1.25F);
        }
    }

    private static int coneHeight(int rot, int dx, int dz, BlockPos base) {
        int[][] h = {
            {2, 3, 1},
            {4, 6, 4},
            {1, 3, 2}
        };
        int rx = dx;
        int rz = dz;
        for (int r = 0; r < rot; r++) {
            int tx = rx;
            rx = -rz;
            rz = tx;
        }
        int height = h[rz + 1][rx + 1];
        int jitter = (int) Math.floorMod(mix(base.asLong() ^ (0x51ED270B72F3D1A5L + (dx * 3 + dz) * 0x9E3779B9L)), 5L);
        if (height >= 6 && jitter == 0) {
            return 5;
        }
        if (height == 2 && jitter == 0) {
            return 1;
        }
        return height;
    }

    /** 可安全覆盖的方块：空气、液体、可替换植物/雪层等。实体建筑不会被冰锥破坏。 */
    private static boolean canOverwrite(BlockState cur) {
        if (cur.hasBlockEntity()) {
            return false;
        }
        return cur.isAir() || cur.liquid() || cur.canBeReplaced() || !cur.blocksMotion();
    }

    // ==================== 蓄力：70 格冻结 ====================

    private static void castFreezeField(ServerPlayer player) {
        ServerLevel level = player.level();
        long now = level.getGameTime();
        UUID id = player.getUUID();
        LevelState st = state(level);
        // 长按蓄力 1.5 秒是在右键冰锥之后触发的，不能被同一次右键的 6 秒 CD 挡住；
        // 冻结只对自身独立冷却生效，成功后重新开启一轮右键攻击 CD。
        if (now < st.freezeReady.getOrDefault(id, 0L)) {
            return;
        }
        st.freezeReady.put(id, now + FREEZE_COOLDOWN);
        st.coneReady.put(id, now + CONE_COOLDOWN);

        BlockPos center = player.blockPosition();
        int yLow = Math.max(level.getMinY(), center.getY() - 45);
        int yHigh = Math.min(level.getMaxY() - 1, center.getY() + 45);
        List<BlockPos> positions = new ArrayList<>();
        for (int dx = -FREEZE_RADIUS; dx <= FREEZE_RADIUS; dx++) {
            int x = center.getX() + dx;
            for (int dz = -FREEZE_RADIUS; dz <= FREEZE_RADIUS; dz++) {
                if (dx * dx + dz * dz > FREEZE_RADIUS * FREEZE_RADIUS) {
                    continue;
                }
                int z = center.getZ() + dz;
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                for (int y = yHigh; y >= yLow; y--) {
                    BlockPos p = new BlockPos(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (s.isAir()) {
                        continue;
                    }
                    if (s.liquid() || !s.blocksMotion() || s.canBeReplaced()) {
                        continue;
                    }
                    if (s.hasBlockEntity() || s.getDestroySpeed(level, p) < 0.0F) {
                        break;
                    }
                    positions.add(p.immutable());
                    break;
                }
            }
        }

        Restoration restoration = new Restoration(now + FREEZE_LIFETIME + 20);
        st.restorations.add(restoration);
        st.fills.add(new FreezeFill(positions, restoration));
        consumeDurability(player, 4);
        player.displayClientMessage(Component.translatable("message.end_reverie.weeping_frost.frozen"), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.6F);
        level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1.0D, player.getZ(),
            80, 4.0D, 1.5D, 4.0D, 0.25D);
        level.sendParticles(FROST_DUST, player.getX(), player.getY() + 1.0D, player.getZ(),
            60, 5.0D, 2.0D, 5.0D, 0.3D);
        // 通知施法者客户端：蓄力完成，武器周围出现环绕旋转的小冰晶（持续到本次冻结结束）
        WeepingFrostNetwork.notifyCharged(player, FREEZE_LIFETIME);
    }

    private static BlockState freezeState(ServerLevel level, BlockPos pos) {
        long mixed = mix(pos.asLong() * 0x9E3779B97F4A7C15L + level.getSeed());
        int pick = (int) Math.floorMod(mixed, 100);
        if (pick < 78) {
            // 用外观与原版冰一致、但不会在阳光下融化的城堡冰充当「冰」
            return EndReverie.CASTLE_ICE.get().defaultBlockState();
        }
        return Blocks.BLUE_ICE.defaultBlockState();
    }

    // ==================== 左键：锁定敌人 + 下落雪方块 ====================

    /** 客户端短按左键（主手持有本武器）经网络包通知服务端后调用。 */
    public static void onLeftClick(ServerPlayer player) {
        if (!(player.getMainHandItem().getItem() instanceof WeepingFrostItem)) {
            return;
        }
        ServerLevel level = player.level();
        long now = level.getGameTime();
        UUID id = player.getUUID();
        LevelState st = state(level);
        if (now < st.clickReady.getOrDefault(id, 0L)) {
            return;
        }
        boolean enhanced = isFrozenField(level, player);
        double range = enhanced ? 30.0D : 20.0D;
        int count = enhanced ? 8 : 6;
        float damage = emptyHandDamage(player) * (enhanced ? 6.0F : 4.0F);

        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
            player.getBoundingBox().inflate(range),
            e -> isTarget(player, e) && e.distanceToSqr(player) <= range * range);
        LivingEntity target = candidates.stream()
            .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
            .orElse(null);
        if (target == null) {
            return;
        }
        st.clickReady.put(id, now + CLICK_COOLDOWN);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false));

        double top = target.getY() + target.getBbHeight() + 3.0D;
        int cols = count >= 8 ? 4 : 3;
        int rows = (count + cols - 1) / cols;
        double spacing = 0.8D;
        for (int i = 0; i < count; i++) {
            int col = i % cols;
            int row = i / cols;
            double ox = (col - (cols - 1) / 2.0D) * spacing;
            double oz = (row - (rows - 1) / 2.0D) * spacing;
            SnowCrushEntity block = new SnowCrushEntity(level,
                target.getX() + ox, top + row * 0.25D, target.getZ() + oz, damage, player);
            level.addFreshEntity(block);
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), top + 0.5D, target.getZ(),
            30, 1.2D, 0.8D, 1.2D, 0.05D);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
            SoundEvents.SNOW_BREAK, SoundSource.PLAYERS, 1.0F, 0.8F);
        consumeDurability(player, 1);
    }

    private static boolean isTarget(Player owner, LivingEntity e) {
        if (e == owner || !e.isAlive() || e.isSpectator()) {
            return false;
        }
        if (e.isAlliedTo(owner)) {
            return false;
        }
        return !(e instanceof Player p && p.isCreative());
    }

    // ==================== 每 tick 结算：分帧冻结 / 冰锥伤害 / 分批恢复 ====================

    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (!(event.level() instanceof ServerLevel level)) {
            return;
        }
        LevelState st = STATES.get(level);
        if (st == null) {
            return;
        }
        long now = level.getGameTime();

        // 1) 蓄力冻结：分帧把地表方块换成冰/蓝冰，避免一次性改上万方块卡服
        if (!st.fills.isEmpty()) {
            int budget = FREEZE_FILL_PER_TICK;
            Iterator<FreezeFill> it = st.fills.iterator();
            while (it.hasNext() && budget > 0) {
                FreezeFill fill = it.next();
                while (budget > 0 && fill.cursor < fill.positions.size()) {
                    BlockPos pos = fill.positions.get(fill.cursor++);
                    BlockState cur = level.getBlockState(pos);
                    if (cur.isAir() || cur.liquid() || !cur.blocksMotion() || cur.hasBlockEntity()) {
                        continue;
                    }
                    fill.restoration.blocks.add(new SavedBlock(pos, cur));
                    level.setBlock(pos, freezeState(level, pos), 3);
                    budget--;
                }
                if (fill.cursor >= fill.positions.size()) {
                    it.remove();
                }
            }
        }

        // 2) 冰锥伤害：每个冰锥对每个触碰到的敌人只结算一次
        if (!st.cones.isEmpty()) {
            Iterator<ActiveCone> it = st.cones.iterator();
            while (it.hasNext()) {
                ActiveCone cone = it.next();
                if (now > cone.expire) {
                    it.remove();
                    continue;
                }
                ServerPlayer owner = level.getServer() == null ? null
                    : level.getServer().getPlayerList().getPlayer(cone.owner);
                DamageSource source = owner != null
                    ? frostDamage(level, owner) : level.damageSources().magic();
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, cone.box)) {
                    if (!e.isAlive() || e.isSpectator()) {
                        continue;
                    }
                    if (owner != null && !isTarget(owner, e)) {
                        continue;
                    }
                    if (!cone.hit.add(e.getUUID())) {
                        continue;
                    }
                    // 多个冰锥可能同一 tick 命中同一目标：清掉受击无敌帧，保证每枚冰锥各结算一次
                    e.invulnerableTime = 0;
                    e.hurtServer(level, source, cone.damage);
                    level.sendParticles(ParticleTypes.SNOWFLAKE, e.getX(), e.getY() + e.getBbHeight() * 0.5D, e.getZ(),
                        10, 0.4D, 0.5D, 0.4D, 0.05D);
                }
            }
        }

        // 3) 到期恢复原方块：只恢复仍是冰类的格子，逐 tick 限量
        int restoreBudget = RESTORE_PER_TICK;
        Iterator<Restoration> rit = st.restorations.iterator();
        while (rit.hasNext()) {
            Restoration r = rit.next();
            if (now < r.dueTick) {
                continue;
            }
            while (restoreBudget > 0 && r.cursor < r.blocks.size()) {
                SavedBlock sb = r.blocks.get(r.cursor++);
                if (isIceMaterial(level.getBlockState(sb.pos))) {
                    level.setBlock(sb.pos, sb.prev, 3);
                    restoreBudget--;
                }
            }
            if (r.cursor >= r.blocks.size()) {
                rit.remove();
            }
        }

        if (st.fills.isEmpty() && st.cones.isEmpty() && st.restorations.isEmpty()) {
            STATES.remove(level);
        }
    }

    // ==================== 环境判定 / 公共工具 ====================

    /** 玩家周围 70 格内是否有「大量冰或蓝冰」（>= {@link #AMBIENT_THRESHOLD} 个）。 */
    public static boolean isFrozenField(ServerLevel level, Player player) {
        BlockPos c = player.blockPosition();
        int low = Math.max(level.getMinY(), c.getY() - 45);
        int high = Math.min(level.getMaxY() - 1, c.getY() + 45);
        return countIce(level, c, low, high, AMBIENT_THRESHOLD) >= AMBIENT_THRESHOLD;
    }

    /**
     * 按已加载区块的 section 调色板统计冰/蓝冰数量：先用 {@code maybeHas} 跳过完全不含冰的 section，
     * 命中的 section 再用调色板计数，避免逐格遍历上百万方块。
     */
    private static int countIce(ServerLevel level, BlockPos c, int low, int high, int need) {
        int found = 0;
        int r = AMBIENT_RADIUS;
        int minChunkX = (c.getX() - r) >> 4;
        int maxChunkX = (c.getX() + r) >> 4;
        int minChunkZ = (c.getZ() - r) >> 4;
        int maxChunkZ = (c.getZ() + r) >> 4;
        int minSection = low >> 4;
        int maxSection = high >> 4;
        int baseSection = level.getMinY() >> 4;
        double reach = (r + 12.0D) * (r + 12.0D);
        int[] counter = new int[1];
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            double dxc = (cx << 4) + 8.5D - (c.getX() + 0.5D);
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                double dzc = (cz << 4) + 8.5D - (c.getZ() + 0.5D);
                if (dxc * dxc + dzc * dzc > reach) {
                    continue;
                }
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                LevelChunkSection[] sections = chunk.getSections();
                for (int sy = minSection; sy <= maxSection; sy++) {
                    int idx = sy - baseSection;
                    if (idx < 0 || idx >= sections.length) {
                        continue;
                    }
                    LevelChunkSection section = sections[idx];
                    if (section == null || section.hasOnlyAir() || !section.maybeHas(WeepingFrostCombat::isIceMaterial)) {
                        continue;
                    }
                    counter[0] = 0;
                    section.getStates().count((state, n) -> {
                        if (isIceMaterial(state)) {
                            counter[0] += n;
                        }
                    });
                    found += counter[0];
                    if (found >= need) {
                        return found;
                    }
                }
            }
        }
        return found;
    }

    public static boolean isIceMaterial(BlockState state) {
        return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)
            || state.is(EndReverie.CASTLE_ICE.get()) || state.is(EndReverie.HEART_ICE.get());
    }

    /** 玩家空手攻击力：取 ATTACK_DAMAGE 属性的基础值（不含武器与临时修饰符，原版为 1）。 */
    public static float emptyHandDamage(Player player) {
        return (float) Math.max(1.0D, player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE));
    }

    public static DamageSource frostDamage(ServerLevel level, LivingEntity attacker) {
        Holder<DamageType> holder = level.registryAccess()
            .lookupOrThrow(Registries.DAMAGE_TYPE)
            .get(ResourceKey.create(Registries.DAMAGE_TYPE,
                Identifier.fromNamespaceAndPath(EndReverie.MODID, DAMAGE_ID)))
            .map(h -> (Holder<DamageType>) h)
            .orElse(null);
        if (holder == null) {
            return attacker instanceof Player p
                ? level.damageSources().playerAttack(p)
                : level.damageSources().mobAttack(attacker);
        }
        return new DamageSource(holder, attacker, attacker);
    }

    private static void consumeDurability(ServerPlayer player, int amount) {
        if (player.isCreative()) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (stack.getItem() instanceof WeepingFrostItem) {
            stack.hurtAndBreak(amount, player, EquipmentSlot.MAINHAND);
        }
    }

    /** SplitMix64 混合：用于环境/位置的确定性取值。 */
    private static long mix(long h) {
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
