package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.event.TickEvent;

/**
 * 客户端输入：空手且佩戴灾厄之子护符时，
 * 短按左键（攻击键）发横向斩击、短按右键（使用键）发纵向斩击；只在按下的上升沿触发一次。
 * 服务端收到请求后统一结算伤害与破坏（见 {@link CalamityAmuletCombat}）。
 */
public final class CalamityAmuletClient {

    private static boolean attackWasDown;
    private static boolean useWasDown;

    private CalamityAmuletClient() {}

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean eligible = player != null && mc.screen == null && Accessories.canUseAmulet(player);
        boolean attackDown = eligible && mc.options.keyAttack.isDown();
        boolean useDown = eligible && mc.options.keyUse.isDown();

        if (attackDown && !attackWasDown) {
            AccessoryNetwork.sendAction(AccessoryNetwork.ACTION_HORIZONTAL);
            player.swing(InteractionHand.MAIN_HAND);
        }
        if (useDown && !useWasDown) {
            // 右键与可交互实体（村民、展示框、船/矿车、坐骑等）交互时放行原版，不触发斩击。
            // 方块交互由服务端 useItemOn 结果权威判定，避免本地猜测方块行为导致不一致。
            if (!AmuletInteractionGuard.isInteractiveEntityHit(player.level(), player, mc.hitResult)) {
                AccessoryNetwork.sendAction(AccessoryNetwork.ACTION_VERTICAL);
                player.swing(InteractionHand.MAIN_HAND);
            }
        }
        attackWasDown = attackDown;
        useWasDown = useDown;
    }
}
