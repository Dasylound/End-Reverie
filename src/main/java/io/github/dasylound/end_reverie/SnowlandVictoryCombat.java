package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「雪国胜利之剑」的服务端战斗逻辑：
 * <ul>
 *   <li>光炮：半径 0.5 格的冰蓝射线，沿途破坏可破坏方块，伤害为 (基础攻击力 + 1) × 10；</li>
 *   <li>左键：召出 / 收回浮空剑灵实体；</li>
 *   <li>剑灵横扫：技能结算，伤害为 (基础攻击力 + 1) × 6 并带击退；</li>
 *   <li>剑灵自动格挡：在 {@link LivingAttackEvent} 阶段拦下即将落到主人身上的攻击，
 *       同一玩家 5 秒内最多触发一次。</li>
 * </ul>
 */
public final class SnowlandVictoryCombat {
    /** 光炮射程（格）。 */
    private static final double BEAM_RANGE = 28.0D;
    /** 光炮半径（格）。 */
    private static final double BEAM_RADIUS = 0.5D;
    /** 光炮伤害倍率：(基础攻击力 + 1) × 10。 */
    private static final float BEAM_DAMAGE_MULT = 10.0F;
    /** 横扫伤害倍率：(基础攻击力 + 1) × 6。 */
    private static final float SWEEP_DAMAGE_MULT = 6.0F;
    /** 横扫半径（格）。 */
    private static final double SWEEP_RADIUS = 4.5D;
    /** 剑灵自动格挡冷却：5 秒 = 100 tick。 */
    public static final int BLOCK_COOLDOWN_TICKS = 100;
    /** 剑灵两次横扫之间的间隔。 */
    public static final int STRIKE_COOLDOWN_TICKS = 20;

    private static final DustParticleOptions SWEEP_DUST = new DustParticleOptions(0xB8EEFF, 1.2F);
    /**
     * 光炮粒子（视觉半径 1 格、直径 2 格不变）：
     * 外圈用稍小的粒径 + 更深的冰蓝收出清晰的圆形轮廓，内部用较大的粒径填满、由冰蓝过渡到白色亮核。
     */
    private static final DustParticleOptions BEAM_RIM = new DustParticleOptions(0x45B4F2, 1.80F);
    private static final DustParticleOptions BEAM_MID = new DustParticleOptions(0x78D2FF, 2.20F);
    private static final DustParticleOptions BEAM_PALE = new DustParticleOptions(0xC4F0FF, 2.20F);
    private static final DustParticleOptions BEAM_WHITE = new DustParticleOptions(0xFFFFFF, 2.10F);

    /** 玩家上次成功格挡的时间（游戏刻）。 */
    private static final Map<UUID, Long> BLOCK_READY = new ConcurrentHashMap<>();

    private SnowlandVictoryCombat() {
    }

    // ==================== 左键：切换剑灵状态 ====================

    public static SnowlandVictorySwordEntity findSword(ServerPlayer player) {
        return SnowlandVictorySwordEntity.findOwned(player.level(), player);
    }

    public static boolean hasActiveSword(ServerPlayer player) {
        return findSword(player) != null;
    }

    /** 左键切换：没有剑灵则召出；已有剑灵则收回。 */
    public static void toggle(ServerPlayer player) {
        if (player.isSpectator() || !(player.level() instanceof ServerLevel level)) return;
        SnowlandVictorySwordEntity existing = findSword(player);
        if (existing != null) {
            Vec3 pos = existing.position();
            existing.discard();
            level.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 1.0F, 1.6F);
            return;
        }
        boolean holding = player.getMainHandItem().getItem() instanceof SnowlandVictorySwordItem
            || player.getOffhandItem().getItem() instanceof SnowlandVictorySwordItem;
        if (!holding) return;

        SnowlandVictorySwordEntity sword = new SnowlandVictorySwordEntity(
            EndReverie.SNOWLAND_VICTORY_SWORD_ENTITY.get(), level);
        sword.bindOwner(player);
        Vec3 spawn = SnowlandVictorySwordEntity.followPosition(player);
        sword.setPos(spawn.x, spawn.y, spawn.z);
        sword.setYRot(player.getYRot());
        level.addFreshEntity(sword);

        level.playSound(null, spawn.x, spawn.y, spawn.z,
            SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 1.0F, 0.75F);
    }

    /** 剑灵状态下右键：命令剑飞向锁定目标横扫。 */
    public static void orderStrike(ServerPlayer player) {
        SnowlandVictorySwordEntity sword = findSword(player);
        if (sword == null) return;
        if (!sword.orderStrike(player)) {
            player.displayClientMessage(Component.translatable(
                    "message.end_reverie.snowland_victory_sword.no_target")
                .withStyle(ChatFormatting.AQUA), true);
        }
    }

    // ==================== 右键：冰蓝光炮 ====================

    public static void fireBeam(ServerPlayer player, ItemStack stack) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (player.getCooldowns().isOnCooldown(stack)) return;

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(BEAM_RANGE));

        // 1) 沿射线寻找不可破坏方块：光炮到此为止，不会穿透基岩/屏障等
        double stop = BEAM_RANGE;
        for (double d = 0.25D; d <= BEAM_RANGE; d += 0.25D) {
            Vec3 point = eye.add(look.scale(d));
            BlockPos pos = BlockPos.containing(point);
            if (!level.isLoaded(pos)) {
                stop = d;
                break;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (isProtected(state) || state.getDestroySpeed(level, pos) < 0.0F) {
                stop = d;
                break;
            }
        }
        end = eye.add(look.scale(stop));

        // 2) 收集并破坏半径 0.5 格圆柱内的可破坏方块
        Set<BlockPos> toBreak = new LinkedHashSet<>();
        for (double d = 0.2D; d <= stop; d += 0.2D) {
            Vec3 point = eye.add(look.scale(d));
            int minX = (int) Math.floor(point.x - BEAM_RADIUS);
            int minY = (int) Math.floor(point.y - BEAM_RADIUS);
            int minZ = (int) Math.floor(point.z - BEAM_RADIUS);
            int maxX = (int) Math.floor(point.x + BEAM_RADIUS);
            int maxY = (int) Math.floor(point.y + BEAM_RADIUS);
            int maxZ = (int) Math.floor(point.z + BEAM_RADIUS);
            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        if (distanceSqToBlock(point, x, y, z) <= BEAM_RADIUS * BEAM_RADIUS + 1.0E-6D) {
                            toBreak.add(new BlockPos(x, y, z));
                        }
                    }
                }
            }
        }
        for (BlockPos pos : toBreak) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.liquid() || isProtected(state)) continue;
            if (state.getDestroySpeed(level, pos) < 0.0F) continue;
            level.destroyBlock(pos, true, player);
        }

        // 3) 伤害：命中判定框与光炮圆柱相交的敌人，每名敌人结算一次
        float base = WeepingFrostCombat.emptyHandDamage(player);
        float damage = (base + 1.0F) * BEAM_DAMAGE_MULT;
        DamageSource source = level.damageSources().playerAttack(player);
        AABB search = new AABB(eye, end).inflate(1.5D);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, search,
            e -> e != player && e.isAlive() && !e.isSpectator()
                && !player.isAlliedTo(e)
                && !(e instanceof Player p && p.isCreative()))) {
            if (target.getBoundingBox().inflate(BEAM_RADIUS).clip(eye, end).isEmpty()) continue;
            target.invulnerableTime = 0;
            target.hurtServer(level, source, damage);
        }

        // 4) 光炮视觉：纯粒子构成的圆形光柱（视觉半径 1 格、直径 2 格不变），高密度、冰蓝夹白
        spawnBeamParticles(level, eye, look, stop);
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
            SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.55F);
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
            SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 0.8F, 1.7F);

        // 5) 冷却、耐久与挥手动画
        player.getCooldowns().addCooldown(stack, SnowlandVictorySwordItem.BEAM_COOLDOWN_TICKS);
        if (!player.isCreative()) {
            stack.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        }
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
    }

    /**
     * 沿光炮射线铺一条由尘雾粒子组成的实心圆形光柱：视觉半径约 1 格（直径约 2 格）不变。
     * <ul>
     *   <li>每一层都用「外圈 + 中环 + 内环 + 亮核」四圈同心粒子把整个圆面填满，中间不留空隙；</li>
     *   <li>外圈 20 粒、半径 0.80、粒径 1.80、深冰蓝，相邻几乎相切，收出连续清晰的圆形外轮廓；
     *       外层粒子向外再延伸约 0.14~0.27 格，因此最外缘正好落在半径 1 格附近；</li>
     *   <li>内部粒径向中心逐渐变浅并夹入白色（冰蓝夹白），中心为白色亮核；</li>
     *   <li>层距 0.27 格（小于外圈粒子的最小宽度），相邻两层在任意视角下都相互搭接，沿光柱不会断续；</li>
     *   <li>每层旋转一定角度，避免层层对齐形成纵向缝隙。</li>
     * </ul>
     */
    private static void spawnBeamParticles(ServerLevel level, Vec3 eye, Vec3 look, double length) {
        Vec3 forward = look.normalize();
        Vec3 upRef = Math.abs(forward.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = forward.cross(upRef).normalize();
        Vec3 up = right.cross(forward).normalize();
        double startDist = 0.55D;
        double layerStep = 0.27D;
        int layer = 0;
        for (double d = startDist; d <= length; d += layerStep, layer++) {
            Vec3 c = eye.add(forward.scale(d));
            double rot = layer * 0.37D;

            // 外圈：20 粒，半径 0.80，深冰蓝，收出圆形外轮廓
            double rimAngle = rot;
            for (int i = 0; i < 20; i++) {
                double a = rimAngle + i * (Math.PI * 2.0D / 20.0D);
                Vec3 p = c.add(right.scale(Math.cos(a) * 0.80D)).add(up.scale(Math.sin(a) * 0.80D));
                level.sendParticles(BEAM_RIM, p.x, p.y, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }

            // 中环：10 粒，半径 0.52，冰蓝夹少量亮蓝白
            double midAngle = rot * 1.3D + 0.31D;
            for (int i = 0; i < 10; i++) {
                double a = midAngle + i * (Math.PI * 2.0D / 10.0D);
                Vec3 p = c.add(right.scale(Math.cos(a) * 0.52D)).add(up.scale(Math.sin(a) * 0.52D));
                level.sendParticles((i % 4) == 0 ? BEAM_PALE : BEAM_MID,
                    p.x, p.y, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }

            // 内环：6 粒，半径 0.26，亮蓝白夹白
            double innerAngle = rot * 1.7D + 0.63D;
            for (int i = 0; i < 6; i++) {
                double a = innerAngle + i * (Math.PI * 2.0D / 6.0D);
                Vec3 p = c.add(right.scale(Math.cos(a) * 0.26D)).add(up.scale(Math.sin(a) * 0.26D));
                level.sendParticles((i % 3) == 0 ? BEAM_WHITE : BEAM_PALE,
                    p.x, p.y, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }

            // 轴心：白色亮核
            level.sendParticles(BEAM_WHITE, c.x, c.y, c.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        // 终点补一小簇浅蓝/白色粒子封口
        Vec3 tail = eye.add(forward.scale(length));
        level.sendParticles(BEAM_PALE, tail.x, tail.y, tail.z, 14, 0.24D, 0.24D, 0.24D, 0.005D);
        level.sendParticles(BEAM_WHITE, tail.x, tail.y, tail.z, 8, 0.18D, 0.18D, 0.18D, 0.0D);
    }

    private static double distanceSqToBlock(Vec3 point, int bx, int by, int bz) {
        double dx = Math.max(Math.max(bx - point.x, 0.0D), point.x - (bx + 1));
        double dy = Math.max(Math.max(by - point.y, 0.0D), point.y - (by + 1));
        double dz = Math.max(Math.max(bz - point.z, 0.0D), point.z - (bz + 1));
        return dx * dx + dy * dy + dz * dz;
    }

    private static boolean isProtected(BlockState state) {
        return state.is(Blocks.BEDROCK)
            || state.is(Blocks.BARRIER)
            || state.is(Blocks.END_PORTAL_FRAME)
            || state.is(Blocks.END_PORTAL)
            || state.is(Blocks.END_GATEWAY)
            || state.is(Blocks.COMMAND_BLOCK)
            || state.is(Blocks.REPEATING_COMMAND_BLOCK)
            || state.is(Blocks.CHAIN_COMMAND_BLOCK)
            || state.is(Blocks.STRUCTURE_BLOCK)
            || state.is(Blocks.JIGSAW)
            || state.is(Blocks.LIGHT);
    }

    // ==================== 剑灵横扫 ====================

    public static void performSweep(ServerLevel level, ServerPlayer owner, LivingEntity primary, Vec3 center) {
        float base = WeepingFrostCombat.emptyHandDamage(owner);
        float damage = (base + 1.0F) * SWEEP_DAMAGE_MULT;
        DamageSource source = level.damageSources().playerAttack(owner);
        AABB box = new AABB(center.x - SWEEP_RADIUS, center.y - SWEEP_RADIUS, center.z - SWEEP_RADIUS,
            center.x + SWEEP_RADIUS, center.y + SWEEP_RADIUS, center.z + SWEEP_RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
            e -> e != owner && e.isAlive() && !e.isSpectator()
                && !owner.isAlliedTo(e)
                && !(e instanceof Player p && p.isCreative()))) {
            Vec3 targetCenter = target.getBoundingBox().getCenter();
            double reach = SWEEP_RADIUS + target.getBbWidth() * 0.5D;
            if (targetCenter.distanceToSqr(center) > reach * reach) continue;
            target.invulnerableTime = 0;
            if (target.hurtServer(level, source, damage)) {
                target.knockback(0.85D, target.getX() - center.x, target.getZ() - center.z);
            }
        }

        // 横扫冰环粒子：一圈向外扩散的冰蓝尘埃与雪花
        for (int i = 0; i < 36; i++) {
            double angle = i * (Math.PI * 2.0D / 36.0D);
            Vec3 point = center.add(Math.cos(angle) * SWEEP_RADIUS * 0.75D, 0.0D,
                Math.sin(angle) * SWEEP_RADIUS * 0.75D);
            level.sendParticles(SWEEP_DUST, point.x, point.y, point.z, 1, 0.18D, 0.16D, 0.18D, 0.03D);
        }
        level.sendParticles(ParticleTypes.SNOWFLAKE, center.x, center.y, center.z,
            18, SWEEP_RADIUS * 0.55D, 0.45D, SWEEP_RADIUS * 0.55D, 0.05D);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z,
            6, 1.6D, 0.35D, 1.6D, 0.0D);
        level.playSound(null, center.x, center.y, center.z,
            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.25F, 0.85F);
        level.playSound(null, center.x, center.y, center.z,
            SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.7F, 1.05F);
    }

    // ==================== 剑灵自动格挡 ====================

    /** 即将判定到玩家身上的攻击：若剑灵待命且冷却就绪，则飞身挡下并取消这次伤害。 */
    public static boolean onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()) return false;
        if (!(event.getEntity() instanceof ServerPlayer player)) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;

        long now = level.getGameTime();
        Long ready = BLOCK_READY.get(player.getUUID());
        if (ready != null && now < ready) return false;

        SnowlandVictorySwordEntity sword = findSword(player);
        if (sword == null || sword.getSwordState() != SnowlandVictorySwordEntity.STATE_FOLLOW) return false;

        DamageSource source = event.getSource();
        Entity attacker = source.getDirectEntity();
        if (attacker == null) attacker = source.getEntity();
        if (attacker == null || attacker == player || attacker == sword) return false;

        Vec3 eye = player.getEyePosition();
        Vec3 flat;
        if (attacker instanceof net.minecraft.world.entity.projectile.Projectile projectile
            && projectile.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D) {
            // 弹射物命中瞬间几乎贴在玩家身上：用其飞行方向的反方向作为来袭方向
            Vec3 motion = projectile.getDeltaMovement();
            flat = new Vec3(-motion.x, 0.0D, -motion.z);
        } else {
            Vec3 from = attacker.getBoundingBox().getCenter();
            flat = new Vec3(from.x - eye.x, 0.0D, from.z - eye.z);
        }
        if (flat.lengthSqr() < 1.0E-4D) {
            Vec3 look = player.getLookAngle();
            flat = new Vec3(look.x, 0.0D, look.z);
        }
        if (flat.lengthSqr() < 1.0E-4D) flat = new Vec3(0.0D, 0.0D, 1.0D);
        flat = flat.normalize();

        Vec3 blockPos = player.position()
            .add(0.0D, player.getBbHeight() * 0.62D, 0.0D)
            .add(flat.scale(1.35D));
        sword.startBlock(now, blockPos, flat);
        BLOCK_READY.put(player.getUUID(), now + BLOCK_COOLDOWN_TICKS);

        level.playSound(null, blockPos.x, blockPos.y, blockPos.z,
            SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.6F, 1.25F);
        level.playSound(null, blockPos.x, blockPos.y, blockPos.z,
            SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 1.0F, 1.8F);
        return true;
    }

    /** 左键用于切换剑灵状态，因此持有本武器时取消普通近战挥砍，避免误伤。 */
    public static boolean onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        return player != null && player.getMainHandItem().getItem() instanceof SnowlandVictorySwordItem;
    }
}
