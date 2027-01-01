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
            AccessoryNetwork.sendAction(AccessoryNetwork.ACTION_VERTICAL);
            player.swing(InteractionHand.MAIN_HAND);
        }
        attackWasDown = attackDown;
        useWasDown = useDown;
    }
}
