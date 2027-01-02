package io.github.dasylound.end_reverie;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;

/**
 * 原版「控制 → 按键绑定」界面中的自定义技能键。
 *
 * <p>两项技能默认均为「未绑定」，此时按能力组合自动回退：
 * <ul>
 *   <li>仅海洋庇护：空手右键释放巨浪；</li>
 *   <li>仅灾厄之子护符：空手右键释放纵向斩击、空手左键释放横向斩击；</li>
 *   <li>同时具备两者：空手右键归护符纵向斩击，默认 <b>J 键</b> 释放巨浪。</li>
 * </ul>
 * 一旦在按键绑定界面给某项技能设置了按键，该技能就只由自定义键触发，
 * 右键恢复原版交互（或留给另一项未绑定的技能）。
 */
public final class EndReverieKeyBinds {

    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "end_reverie"));

    /** 海洋庇护：释放巨浪 */
    public static final KeyMapping OCEAN_WAVE = new KeyMapping(
        "key.end_reverie.ocean_wave", -1, CATEGORY);

    /** 灾厄之子护符：纵向斩击（横斩仍为空手左键） */
    public static final KeyMapping AMULET_VERTICAL = new KeyMapping(
        "key.end_reverie.amulet_vertical", -1, CATEGORY);

    private EndReverieKeyBinds() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OCEAN_WAVE);
        event.register(AMULET_VERTICAL);
    }
}
