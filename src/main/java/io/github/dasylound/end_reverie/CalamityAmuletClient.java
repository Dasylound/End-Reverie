package io.github.dasylound.end_reverie;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.event.TickEvent;
import org.lwjgl.glfw.GLFW;

/**
 * 客户端输入协调：空手佩戴灾厄之子护符 / 拥有海洋庇护时的技能触发。
 *
 * <p>两项冲突技能均可在原版「控制 → 按键绑定」界面自定义；未绑定时按以下默认回退：
 * <ul>
 *   <li>空手左键：护符横向斩击（始终如此）；</li>
 *   <li>仅佩戴护符：空手右键 → 护符纵向斩击；</li>
 *   <li>仅海洋庇护：空手右键 → 巨浪（服务端交互失败时才放，保证箱子、门等交互优先）；</li>
 *   <li>同时具备两者：空手右键 → 护符纵向斩击，<b>J 键</b> → 巨浪。</li>
 * </ul>
 * 自定义键绑定后，对应技能改由该键的上沿触发，右键不再触发该技能。
 */
public final class CalamityAmuletClient {

    private static boolean attackWasDown;
    private static boolean useWasDown;
    private static boolean jWasDown;
    private static boolean waveKeyWasDown;
    private static boolean amuletKeyWasDown;
    private static Boolean lastRightClickWaveMode;

    private CalamityAmuletClient() {}

    /** 当前客户端是否把空手右键交给巨浪（RightClickEmpty 与服务端模式同步共用） */
    public static boolean isRightClickWaveMode() {
        return Boolean.TRUE.equals(lastRightClickWaveMode);
    }

    private static boolean sameKey(KeyMapping a, KeyMapping b) {
        return !a.isUnbound() && a.getKey().equals(b.getKey());
    }

    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            resetStates();
            AccessoryNetwork.resetChargeSupport();
            return;
        }
        if (mc.screen != null) {
            resetStates();
            return;
        }

        boolean amulet = Accessories.canUseAmulet(player);
        boolean ocean = OceanAttunementPermanent.hasAttunementOnClient(player);
        boolean both = amulet && ocean;
        boolean waveKeyBound = !EndReverieKeyBinds.OCEAN_WAVE.isUnbound();
        boolean amuletKeyBound = !EndReverieKeyBinds.AMULET_VERTICAL.isUnbound();
        boolean useIsCustom = sameKey(EndReverieKeyBinds.OCEAN_WAVE, mc.options.keyUse)
            || sameKey(EndReverieKeyBinds.AMULET_VERTICAL, mc.options.keyUse);

        // 右键是否归「巨浪」：仅海洋庇护、未戴护符、巨浪未绑定自定义键。
        boolean rightClickWave = ocean && !amulet && !waveKeyBound
            && !sameKey(EndReverieKeyBinds.AMULET_VERTICAL, mc.options.keyUse);
        // 右键是否归「护符纵斩」：护符可用、纵斩未绑定自定义键，且右键未被任一自定义键占用。
        boolean rightClickSlash = amulet && !amuletKeyBound && !useIsCustom;
        // J 键默认给巨浪：同时具备海洋庇护与护符，且巨浪没有自定义按键。
        boolean jWave = both && !waveKeyBound;

        // 把「右键是否允许放巨浪」同步到服务端，服务端方块/实体交互 Mixin 据此判定。
        if (lastRightClickWaveMode == null || lastRightClickWaveMode != rightClickWave) {
            OceanWaveNetwork.sendMode(rightClickWave);
            lastRightClickWaveMode = rightClickWave;
        }

        boolean attackDown = amulet && mc.options.keyAttack.isDown()
            && !sameKey(EndReverieKeyBinds.AMULET_VERTICAL, mc.options.keyAttack);
        boolean useDown = mc.options.keyUse.isDown();
        boolean jDown = jWave && InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_J);
        boolean waveKeyDown = ocean && waveKeyBound && EndReverieKeyBinds.OCEAN_WAVE.isDown();
        boolean amuletKeyDown = amulet && amuletKeyBound && EndReverieKeyBinds.AMULET_VERTICAL.isDown();

        // 左键横斩
        if (attackDown && !attackWasDown) {
            AccessoryNetwork.sendAction(AccessoryNetwork.ACTION_HORIZONTAL);
            player.swing(InteractionHand.MAIN_HAND);
        }

        // 纵向斩击：自定义键或右键回退
        if (amuletKeyDown && !amuletKeyWasDown) {
            AccessoryNetwork.sendAction(AccessoryNetwork.ACTION_VERTICAL);
            player.swing(InteractionHand.MAIN_HAND);
        } else if (rightClickSlash && useDown && !useWasDown) {
            // 右键与可交互实体（村民、展示框、船/矿车、坐骑等）或可交互方块
            //（箱子、机器、终端、拉杆、门等，客户端确定性判定）交互时放行原版，
            // 不发斩击包——不再依赖服务端 useItemOn 结果的包顺序竞争。
            if (!AmuletInteractionGuard.isInteractiveEntityHit(player.level(), player, mc.hitResult)
                && !AmuletInteractionGuard.isInteractiveBlockHit(player.level(), player, mc.hitResult)) {
                AccessoryNetwork.sendAction(AccessoryNetwork.ACTION_VERTICAL);
                player.swing(InteractionHand.MAIN_HAND);
            }
        }

        // 巨浪：自定义键或 J 键回退；右键回退由服务端交互完成后统一判定，保证交互优先。
        if ((waveKeyDown && !waveKeyWasDown) || (jDown && !jWasDown)) {
            OceanWaveNetwork.sendCast();
            player.swing(InteractionHand.MAIN_HAND);
        }

        attackWasDown = attackDown;
        useWasDown = useDown;
        jWasDown = jDown;
        waveKeyWasDown = waveKeyDown;
        amuletKeyWasDown = amuletKeyDown;
    }

    private static void resetStates() {
        attackWasDown = false;
        useWasDown = false;
        jWasDown = false;
        waveKeyWasDown = false;
        amuletKeyWasDown = false;
        lastRightClickWaveMode = null;
    }
}
