package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.LogicalSide;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 玩家空手右键掀起的巨浪：与海龙欧格娜的巨浪使用同一套参数与推进逻辑——
 * 每 tick 前进 2 格、铺设 7 格宽 × 3 格高的水带、冲毁可破坏方块、对沿途非海洋生物造成 32 点伤害与击退；
 * 推进完成后水墙保持 2 秒，然后把本次生成的所有水方块填充为空气（周围海水会自然回流），
 * 被冲毁的实体方块保持破坏效果。
 */
public final class OceanWave {
    private static final List<OceanWave> ACTIVE = new ArrayList<>();
    private static final double RADIUS = 6.5D;
    private static final float DAMAGE = 32.0F;
    private static final double KNOCKBACK = 1.2D;
    /** 推进结束后水墙停留 2 秒（40 tick）再清除 */
    private static final int HOLD_TICKS = 40;

    private final ServerLevel level;
    private final Player owner;
    private final Vec3 direction;
    private final int baseY;
    private final int length;
    private final Map<BlockPos, BlockState> placed = new HashMap<>();
    /** 本次巨浪已命中的实体，避免推进/保持阶段重复结算 */
    private final Set<UUID> hit = new HashSet<>();
    private final double startX, startZ;
    private double x, z;
    private int traveled = 0;
    private int holdTicks = 0;

    private OceanWave(ServerLevel level, Player owner, Vec3 direction) {
        this.level = level;
        this.owner = owner;
        this.direction = direction;
        // 跟随施法者所在高度，而不是写死海平面：在陆地、洞穴、深水中都能看到巨浪
        this.baseY = Mth.floor(owner.getY()) - 1;
        this.length = 30 + level.random.nextInt(11); // 30~40 格，与海龙一致
        this.x = owner.getX() + direction.x * 2.0D;
        this.z = owner.getZ() + direction.z * 2.0D;
        this.startX = this.x;
        this.startZ = this.z;
    }

    /** 从玩家正前方掀起巨浪 */
    public static void cast(ServerLevel level, Player player) {
        Vec3 forward = player.getForward();
        Vec3 dir = new Vec3(forward.x, 0.0D, forward.z);
        if (dir.lengthSqr() < 0.01D) {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            dir = new Vec3(-Mth.sin(yaw), 0.0D, Mth.cos(yaw));
        }
        OceanWave wave = new OceanWave(level, player, dir.normalize());
        ACTIVE.add(wave);
        wave.advance(); // 立即推进第一步，给右键即时反馈
    }

    /** 每 tick 推进所有活跃巨浪；玩家死亡或离开该世界时立即清理残留水 */
    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (event.side() != LogicalSide.SERVER || ACTIVE.isEmpty()) return;
        Level tickLevel = event.level();
        for (Iterator<OceanWave> it = ACTIVE.iterator(); it.hasNext(); ) {
            OceanWave wave = it.next();
            if (wave.level != tickLevel) continue;
            if (!wave.owner.isAlive() || wave.owner.level() != wave.level) {
                wave.clear();
                it.remove();
                continue;
            }
            if (wave.traveled < wave.length) {
                wave.advance();
            } else {
                // 水墙铺开后保持 2 秒，期间触碰水墙的实体同样吃到海龙巨浪伤害
                wave.tickHold();
                if (++wave.holdTicks >= HOLD_TICKS) {
                    wave.clear();
                    it.remove();
                }
            }
        }
    }

    private void advance() {
        Vec3 right = new Vec3(-this.direction.z, 0.0D, this.direction.x);
        for (int step = 0; step < 2 && this.traveled < this.length; step++) {
            this.traveled += 1;
            this.x += this.direction.x;
            this.z += this.direction.z;
            for (int w = -3; w <= 3; w++) {
                int bx = Mth.floor(this.x + right.x * w);
                int bz = Mth.floor(this.z + right.z * w);
                for (int by = this.baseY; by <= this.baseY + 2; by++) {
                    BlockPos p = new BlockPos(bx, by, bz);
                    BlockState original = this.level.getBlockState(p);
                    if (OgnaEntity.isIndestructible(this.level, p)) continue;
                    this.placed.putIfAbsent(p, original);
                    // flag=2：只同步客户端，不触发流体扩散，保证保持期形状稳定、清除时无残留
                    if (original.isAir() || original.is(Blocks.WATER)) {
                        this.level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
                    } else {
                        this.level.destroyBlock(p, false);
                        this.level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
                    }
                }
            }
            Vec3 crest = new Vec3(this.x, this.baseY + 1.0D, this.z);
            this.damageAround(crest);
            this.level.sendParticles(ParticleTypes.SPLASH, crest.x, crest.y, crest.z, 18,
                4.0D, 2.5D, 4.0D, 0.25D);
        }
    }

    /** 与海龙 OgnaEntity.isPreyType 完全一致的伤害过滤 */
    private boolean isExempt(LivingEntity living) {
        if (living == null || living == this.owner || !living.isAlive()) return true;
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) return true;
        if (living instanceof Player player && OceanPactEvents.isProtected(player, null)) return true;
        if (living instanceof net.minecraft.world.entity.decoration.ArmorStand) return true;
        if (living.getType() == EndReverie.OGNA.get()
            || living.getType() == EntityType.DROWNED) return true;
        if (living.getType() == EndReverie.TULOMERO.get()) return false;
        return living.getType().is(EntityTypeTags.AQUATIC);
    }

    /** 与海龙巨浪 AoEDamage 完全一致的 32 点伤害 + 1.2 击退 */
    private void applyDamage(LivingEntity living, DamageSource source, Vec3 center) {
        if (!this.hit.add(living.getUUID())) return;
        living.hurt(source, DAMAGE);
        living.knockback(KNOCKBACK, living.getX() - center.x, living.getZ() - center.z);
        System.out.println("[OceanWave] hit " + living.getType()
            + " damage=" + DAMAGE + " at (" + living.getX() + "," + living.getY() + "," + living.getZ() + ")");
    }

    /** 推进阶段：与海龙一致，按浪尖 6.5 格半径判定 */
    private void damageAround(Vec3 center) {
        var source = this.level.damageSources().mobAttack(this.owner);
        AABB box = new AABB(center.x - RADIUS, center.y - RADIUS, center.z - RADIUS,
            center.x + RADIUS, center.y + RADIUS, center.z + RADIUS);
        for (LivingEntity living : this.level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (isExempt(living)) continue;
            if (living.getBoundingBox().distanceToSqr(center) > RADIUS * RADIUS + 1.0D) continue;
            applyDamage(living, source, center);
        }
    }

    /** 保持阶段：实体触碰水墙长条（7 格宽 × 3 格高）时同样结算海龙巨浪伤害 */
    private void tickHold() {
        double minX = Math.min(this.startX, this.x) - RADIUS;
        double maxX = Math.max(this.startX, this.x) + RADIUS;
        double minZ = Math.min(this.startZ, this.z) - RADIUS;
        double maxZ = Math.max(this.startZ, this.z) + RADIUS;
        AABB wallBox = new AABB(minX, this.baseY - 1.0D, minZ, maxX, this.baseY + 4.0D, maxZ);
        var source = this.level.damageSources().mobAttack(this.owner);
        for (LivingEntity living : this.level.getEntitiesOfClass(LivingEntity.class, wallBox)) {
            if (isExempt(living)) continue;
            if (living.getY() >= this.baseY + 3.0D
                || living.getY() + living.getBbHeight() <= this.baseY) continue;
            double along = (living.getX() - this.startX) * this.direction.x
                + (living.getZ() - this.startZ) * this.direction.z;
            double side = Math.abs((living.getX() - this.startX) * (-this.direction.z)
                + (living.getZ() - this.startZ) * this.direction.x);
            if (along < -1.0D || along > this.traveled + 1.0D || side > 4.0D) continue;
            applyDamage(living, source, living.position());
        }
    }

    /** 结束清理：把本次巨浪生成的水方块全部填充为空气（flag=3 让周围海水自然回流） */
    private void clear() {
        int cleared = 0;
        for (Map.Entry<BlockPos, BlockState> entry : this.placed.entrySet()) {
            BlockPos p = entry.getKey();
            if (this.level.getBlockState(p).is(Blocks.WATER)) {
                this.level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                cleared++;
            }
        }
        this.placed.clear();
        System.out.println("[OceanWave] cleared water blocks=" + cleared);
    }
}
