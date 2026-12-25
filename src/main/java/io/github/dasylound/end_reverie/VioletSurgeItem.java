package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

import java.util.Optional;

/**
 * 紫电绀澜：右键举矛，准星指向实体时把实体拉向玩家，并每秒消耗 1 点耐久。
 * 未指向实体时不消耗耐久、不吸引；体型越大吸引越弱，BOSS 完全吸不动。
 */
public class VioletSurgeItem extends Item {
    /** 准星最大锁定距离。 */
    private static final double MAX_RANGE = 16.0;
    /** 拉向玩家的速度（格/ tick）。 */
    private static final double PULL_SPEED = 0.75;
    /** 距离玩家小于该值时停止拉动，避免贴身抖动。 */
    private static final double STOP_DIST = 1.6;
    /** 碰撞箱体积达到该值视为 BOSS 级，完全吸不动。 */
    private static final double BOSS_VOLUME = 40.0;

    public VioletSurgeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        // 保留原版长矛右键突刺/蓄力行为，吸引为附加效果（见 onPullTick）
        return super.use(level, player, hand);
    }

    /** 每 tick：右键举矛且准星指向实体时拉拽目标，每 20 tick（1 秒）扣 1 耐久，并产生气旋涡粒子。 */
    public static void onPullTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.side() != net.minecraftforge.fml.LogicalSide.SERVER) return;
        Player player = event.player();
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof VioletSurgeItem)) return;
        Entity target = findTarget(player);
        if (target == null) return; // 未指向实体：不消耗、不吸引
        double strength = pullStrength(target);
        if (strength <= 0.0D) return; // BOSS 完全吸不动，不消耗耐久

        Vec3 toPlayer = player.position().subtract(target.position());
        double dist = toPlayer.length();
        if (dist > STOP_DIST && dist > 1.0E-4) {
            Vec3 dir = toPlayer.scale(1.0 / dist);
            target.setDeltaMovement(dir.scale(PULL_SPEED * strength).add(0.0, 0.12 * strength, 0.0));
            target.hurtMarked = true;
        }
        if (player.level().getGameTime() % 4L == 0L
            && player.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            double cx = target.getX();
            net.minecraft.world.phys.AABB box = target.getBoundingBox();
            double cy = (box.minY + box.maxY) * 0.5;
            double cz = target.getZ();
            for (int i = 0; i < 3; i++) {
                double angle = (serverLevel.getGameTime() + i * 8L) * 0.35;
                double r = 0.35 + target.getRandom().nextDouble() * 0.35;
                serverLevel.sendParticles(ParticleTypes.SMALL_GUST,
                    cx + Math.cos(angle) * r, cy, cz + Math.sin(angle) * r,
                    1, -Math.sin(angle) * 0.25, 0.12, Math.cos(angle) * 0.25, 0.02);
            }
        }
        if (player.level().getGameTime() % 20L == 0L && !player.isCreative()) {
            player.getUseItem().hurtAndBreak(1, player, InteractionHand.MAIN_HAND);
        }
    }

    /** 体型越大吸引越弱；原版与模组 BOSS 完全吸不动。 */
    private static double pullStrength(Entity entity) {
        if (entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
            || entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss
            || entity.getType().is(net.minecraft.tags.EntityTypeTags.create(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("end_reverie", "unpullable")))) {
            return 0.0D;
        }
        AABB box = entity.getBoundingBox();
        double volume = box.getXsize() * box.getYsize() * box.getZsize();
        if (volume >= BOSS_VOLUME) return 0.0D;
        return 1.0D / (1.0D + volume / 3.0D);
    }

    /** 沿准星射线找最近实体；被方块挡住则视为未指向。 */
    private static Entity findTarget(Player player) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 far = eye.add(look.scale(MAX_RANGE));

        BlockHitResult blockHit = level.clip(new ClipContext(
            eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double maxDist = Math.min(MAX_RANGE, eye.distanceTo(blockHit.getLocation()));
        Vec3 end = eye.add(look.scale(maxDist));

        AABB searchBox = new AABB(eye, end).inflate(1.0);
        Entity best = null;
        double bestDist = maxDist + 1.0;
        for (Entity entity : level.getEntities(player, searchBox)) {
            if (entity == player || entity.isSpectator()) continue;
            Optional<Vec3> hit = entity.getBoundingBox().inflate(0.25).clip(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceTo(hit.get());
                if (d < bestDist) {
                    bestDist = d;
                    best = entity;
                }
            }
        }
        return best;
    }
}
