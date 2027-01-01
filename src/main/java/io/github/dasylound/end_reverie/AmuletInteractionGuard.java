package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.projectile.ProjectileUtil;

/**
 * 灾厄之子护符的「右键交互优先」判定：空手右键命中可交互实体时走原版交互，不释放纵向斩击。
 *
 * <p>方块交互不在此处猜测（不同方块可能覆写 useWithoutItem 或 useItemOn，且模组方块行为各异），
 * 而是由服务端 {@code ServerPlayerGameMode.useItemOn} 的返回值权威判定：
 * 只要原版方块交互成功，就跳过这次斩击；否则照常释放纵向斩击（含破坏地面方块）。
 */
public final class AmuletInteractionGuard {

    private AmuletInteractionGuard() {}

    /** 原版空手实体交互距离（生存 3 格、创造 5 格），远处实体不应挡住斩击。 */
    private static double reach(Player player) {
        return Math.max(3.0D, player.entityInteractionRange());
    }

    /** 客户端用：当前准星是否指向一个交互距离内的可交互实体。 */
    public static boolean isInteractiveEntityHit(Level level, Player player, HitResult hit) {
        if (hit == null || hit.getType() != HitResult.Type.ENTITY) return false;
        Entity entity = ((EntityHitResult) hit).getEntity();
        return isInteractiveEntity(entity)
            && player.getEyePosition().distanceToSqr(hit.getLocation()) <= reach(player) * reach(player) + 1.0D;
    }

    /** 服务端用：沿视线射线在实体交互距离内找最近命中，若命中可交互实体（且没被方块挡住）则返回 true。 */
    public static boolean hitsInteractiveEntity(Level level, Player player) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(reach(player)));
        BlockHitResult blockHit = level.clip(new ClipContext(start, end,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDist = blockHit.getType() == HitResult.Type.BLOCK
            ? blockHit.getLocation().distanceToSqr(start) : Double.MAX_VALUE;
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, player, start, end,
            new AABB(start, end).inflate(1.0D),
            e -> e != player && e.isPickable() && isInteractiveEntity(e), 0.3F);
        return entityHit != null && entityHit.getLocation().distanceToSqr(start) <= blockDist + 1.0E-4D;
    }

    /** 空手右键会触发原版交互的实体（村民交易、展示框、上船/矿车、骑乘等）。 */
    public static boolean isInteractiveEntity(Entity entity) {
        return entity instanceof Npc
            || entity instanceof ItemFrame
            || entity instanceof Painting
            || entity instanceof AbstractBoat
            || entity instanceof AbstractMinecart
            || entity instanceof AbstractHorse
            || entity instanceof Strider;
    }
}
