package io.github.dasylound.end_reverie;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * 客户端侧监听：手持玻璃瓶右键时通知服务端尝试捕捉末影精灵。
 * 只负责发包，不取消原版交互（原版路径照常执行，重复时由服务端幂等处理）。
 */
public final class EnderSpriteCatchEvents {
    private EnderSpriteCatchEvents() {}

    /** 准星选中实体（末影精灵）右键：携带目标实体 ID 发给服务端 */
    public static boolean onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide()) return false;
        if (event.getHand() != InteractionHand.MAIN_HAND) return false;
        Player player = event.getEntity();
        if (!player.getMainHandItem().is(Items.GLASS_BOTTLE)) return false;
        if (!(event.getTarget() instanceof EnderSpriteEntity)) return false;
        EnderSpriteCatchNetwork.sendToServer(event.getTarget().getId());
        return false;
    }

    /** 手持玻璃瓶对空气/普通方块右键（射线未命中实体）：发 -1，由服务端在捕捉范围内就近查找 */
    public static boolean onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide()) return false;
        if (event.getHand() != InteractionHand.MAIN_HAND) return false;
        Player player = event.getEntity();
        if (!player.getMainHandItem().is(Items.GLASS_BOTTLE)) return false;
        EnderSpriteCatchNetwork.sendToServer(-1);
        return false;
    }
}
