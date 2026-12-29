package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.EndermanStaffItem;
import java.util.Optional;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 终焉末地权杖的瞄准几何（客户端与服务端共用）：
 * <ul>
 *   <li>{@link #muzzle}：长矛前指姿态下杖首的世界坐标，是光束唯一发射点；</li>
 *   <li>{@link #end}：准星射线真正命中的点（实体优先、其次方块、最后沿视线到最大射程）；</li>
 *   <li>{@link #aimed}：准星射线第一个命中的生物，用于精确伤害与己方仆从治疗；</li>
 *   <li>{@link #holdPoint}：光束前端的吸附悬停点，被锁定的敌人跟随它移动（抬枪即升空）。</li>
 * </ul>
 * 客户端渲染与服务端结算使用同一套几何，保证「对着哪里就射向哪里」在画面和判定上完全一致。
 */
public final class EndermanStaffAim {

    /** 光束最大射程（格）。 */
    public static final float RANGE = 30.0F;
    /** 吸附锚点沿视线的距离（格）：不超过前方遮挡方块，抬枪时整条光束把锁定目标举高。 */
    public static final double HOLD_DISTANCE = 12.0D;
    /** 长矛前指时杖首相对眼睛的前探量，与 end_reverie:item/enderman_staff_spear 的 display 对齐。 */
    private static final double FORWARD = 1.02D;
    private static final double SIDE = 0.30D;
    private static final double DROP = 0.22D;

    private EndermanStaffAim() {}

    /** 杖首：眼睛前方、主手侧偏、略低于视线，随视角实时变化。 */
    public static Vec3 muzzle(Player player, float partialTick) {
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getViewVector(partialTick);
        Vec3 rawRight = look.cross(new Vec3(0.0D, 1.0D, 0.0D));
        Vec3 right = rawRight.lengthSqr() < 1.0E-6D
            ? new Vec3(1.0D, 0.0D, 0.0D) : rawRight.normalize();
        boolean offhand = player.getMainHandItem().getItem() instanceof EndermanStaffItem
            ? false : player.getOffhandItem().getItem() instanceof EndermanStaffItem;
        double side = (player.getMainArm() == HumanoidArm.RIGHT) != offhand ? SIDE : -SIDE;
        return eye.add(look.scale(FORWARD)).add(right.scale(side)).add(0.0D, -DROP, 0.0D);
    }

    /** 一次射线解算的结果：光束终点 + 精确命中的生物（可能为 null）。 */
    public record Result(Vec3 end, LivingEntity aimed) {}

    /** 一次 pick + 一次实体扫描同时算出终点与命中目标，画面与判定共用同一结果。 */
    public static Result resolve(Player player, float partialTick) {
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getViewVector(partialTick);
        HitResult block = player.pick(RANGE, partialTick, false);
        boolean hasBlock = block.getType() == HitResult.Type.BLOCK;
        double limit = hasBlock ? eye.distanceTo(block.getLocation()) : RANGE;
        Vec3 to = eye.add(look.scale(RANGE));

        LivingEntity best = null;
        Vec3 bestHit = null;
        double bestDist = limit + 0.35D;
        AABB area = player.getBoundingBox().inflate(RANGE + 1.0D);
        for (LivingEntity living : player.level().getEntitiesOfClass(LivingEntity.class, area)) {
            if (living == player || !living.isAlive() || living.isSpectator()) continue;
            Optional<Vec3> clip = living.getBoundingBox().inflate(0.25D).clip(eye, to);
            if (clip.isEmpty()) continue;
            double dist = eye.distanceTo(clip.get());
            if (dist < bestDist) {
                bestDist = dist;
                best = living;
                bestHit = clip.get();
            }
        }
        if (bestHit != null) return new Result(bestHit, best);
        return new Result(hasBlock ? block.getLocation() : eye.add(look.scale(RANGE)), null);
    }

    /** 吸附锚点沿视线的距离：不越过前方遮挡方块，最短 1.5 格。 */
    public static double holdDistance(Player player, float partialTick) {
        HitResult block = player.pick(RANGE, partialTick, false);
        if (block.getType() != HitResult.Type.BLOCK) return HOLD_DISTANCE;
        double clear = player.getEyePosition(partialTick).distanceTo(block.getLocation())
            - FORWARD - 0.75D;
        return Math.min(HOLD_DISTANCE, Math.max(1.5D, clear));
    }

    /** 吸附悬停点：光束前端、随视角实时移动；被锁定敌人以此为目的地。 */
    public static Vec3 holdPoint(Player player, float partialTick) {
        return muzzle(player, partialTick)
            .add(player.getViewVector(partialTick).scale(holdDistance(player, partialTick)));
    }

    /** 准星终点：优先被瞄准的实体表面，其次方块表面，最后沿视线延伸到射程尽头。 */
    public static Vec3 end(Player player, float partialTick) {
        return resolve(player, partialTick).end();
    }

    /** 准星精确命中的第一个生物（含己方仆从），实体判定不越过前方遮挡方块。 */
    public static LivingEntity aimed(Player player, float partialTick) {
        return resolve(player, partialTick).aimed();
    }
}
