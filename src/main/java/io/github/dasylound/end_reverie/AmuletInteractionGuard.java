package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 灾厄之子护符的「右键交互优先」判定：空手右键命中可交互实体时走原版交互，不释放纵向斩击。
 *
 * <p>全部判定在客户端确定性完成（不依赖服务端包顺序）：
 * <ul>
 *   <li>可交互实体（村民、展示框、船/矿车、坐骑等）→ 放行原版交互；</li>
 *   <li>带 {@link net.minecraft.world.MenuProvider} 的方块（箱子、机器、终端等）与
 *       拉杆、按钮、门等交互方块 → 放行原版交互。</li>
 * </ul>
 * 命中以上目标时客户端不发斩击包；其余情况照常释放纵向斩击（含破坏地面方块、贯穿生物）。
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

    /**
     * 客户端用：准星是否指向交互距离内「右键会打开界面 / 触发交互」的方块。
     *
     * <p>判定完全在客户端确定性完成（不依赖服务端包顺序）：带 {@link net.minecraft.world.MenuProvider}
     * 的方块（箱子、机器、终端等）右键会打开 GUI；拉杆、按钮、门等常用交互方块按标签识别。
     * 命中这些方块时客户端不发斩击包，右键交给原版交互。
     */
    public static boolean isInteractiveBlockHit(Level level, Player player, HitResult hit) {
        if (!(hit instanceof BlockHitResult blockHit)
            || hit.getType() != HitResult.Type.BLOCK) return false;
        double reachDist = Math.max(3.0D, player.blockInteractionRange());
        if (player.getEyePosition().distanceToSqr(hit.getLocation()) > reachDist * reachDist + 1.0D) return false;
        net.minecraft.core.BlockPos pos = blockHit.getBlockPos();
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        if (state.getMenuProvider(level, pos) != null) return true;
        return state.is(net.minecraft.tags.BlockTags.BUTTONS)
            || state.is(net.minecraft.tags.BlockTags.DOORS)
            || state.is(net.minecraft.tags.BlockTags.WOODEN_TRAPDOORS)
            || state.is(net.minecraft.tags.BlockTags.FENCE_GATES)
            || state.is(net.minecraft.tags.BlockTags.BEDS)
            || state.is(net.minecraft.world.level.block.Blocks.LEVER)
            || state.is(net.minecraft.world.level.block.Blocks.NOTE_BLOCK)
            || state.is(net.minecraft.world.level.block.Blocks.JUKEBOX);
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
