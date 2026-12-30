package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;

/**
 * 「雪国胜利之剑」客户端逻辑：
 * <ul>
 *   <li>左键上升沿 → 通知服务端切换剑灵状态（主手持有本武器，或剑灵已激活时均可）；</li>
 *   <li>剑灵激活期间，第一人称取消整只手的渲染（直接取消 {@link RenderHandEvent}），
 *       第三/第二人称由手持图层 Mixin 跳过剑的物品模型，让玩家看到剑真正离手漂浮；</li>
 *   <li>剑灵形态只保留剑本身的漂浮，不再生成任何环境粒子。</li>
 * </ul>
 */
public final class SnowlandVictoryClient {
    private static boolean attackWasDown;
    /** 客户端缓存的剑灵激活状态（每 tick 更新一次，避免渲染热路径反复扫描实体）。 */
    private static boolean swordActive;

    private SnowlandVictoryClient() {
    }

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            attackWasDown = false;
            swordActive = false;
            return;
        }

        SnowlandVictorySwordEntity own = SnowlandVictorySwordEntity.findOwned(mc.level, player);
        swordActive = own != null;
        boolean holding = player.getMainHandItem().getItem() instanceof SnowlandVictorySwordItem
            || player.getOffhandItem().getItem() instanceof SnowlandVictorySwordItem;
        boolean down = mc.screen == null && mc.options.keyAttack.isDown();
        if (down && !attackWasDown && (holding || own != null)) {
            SnowlandVictoryNetwork.sendToggle();
        }
        attackWasDown = down;
    }

    /** 剑灵形态下是否隐藏手持的这把剑（第一人称整只手取消渲染，第三人称跳过物品模型）。 */
    public static boolean shouldHideHeldSword(ItemStack stack) {
        return swordActive && stack != null && stack.getItem() instanceof SnowlandVictorySwordItem;
    }

    /** 第二/第三人称：判断某个实体手持的这把剑是否应隐藏（该实体身边有属于他的剑灵）。 */
    public static boolean shouldHideHeldSword(int entityId, ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof SnowlandVictorySwordItem)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        if (entityId < 0) return false;
        // 直接扫描世界里的剑灵实体，不依赖每 tick 缓存的 swordActive，避免渲染线程读到过期状态
        if (entityId == mc.player.getId()) {
            return SnowlandVictorySwordEntity.findOwned(mc.level, mc.player) != null;
        }
        for (SnowlandVictorySwordEntity sword : mc.level.getEntitiesOfClass(
            SnowlandVictorySwordEntity.class, mc.player.getBoundingBox().inflate(128.0D))) {
            if (sword.getOwnerEntityIdForRender() == entityId) return true;
        }
        return false;
    }

    /**
     * 第一人称手持渲染：剑灵形态下直接取消整只手（含手臂与武器）的渲染。
     * 返回 true 表示取消事件。
     */
    public static boolean onRenderHand(RenderHandEvent event) {
        if (!swordActive) return false;
        if (event.getHand() != InteractionHand.MAIN_HAND && event.getHand() != InteractionHand.OFF_HAND) {
            return false;
        }
        return event.getItemStack().getItem() instanceof SnowlandVictorySwordItem;
    }
}
