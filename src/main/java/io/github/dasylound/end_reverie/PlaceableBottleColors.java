package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * 可放置玻璃瓶的视觉外观解析：从原物品中读出液体主色、点缀色、瓶身造型、标签与精灵标记。
 * 服务端放置与客户端渲染共用，保证不同药水、药引、瓶装精灵各自呈现正确外观。
 *
 * <p>造型（style）与桌面上的 2D 贴图一一对应：三种药引分别是深色窄瓶、蓝色鼓瓶、白色方瓶；
 * 三种药水沿用标准玻璃瓶但液体带各自贴图的双色纹样（紫中带绿 / 橙中带红 / 蓝色浪花）。
 */
public final class PlaceableBottleColors {

    /** 标准玻璃瓶（原版药水、苍蓝生命药水）。 */
    public static final int STYLE_STANDARD = 0;
    /** 怪力药引：深色窄长瓶 + 暗红叶纹。 */
    public static final int STYLE_MIGHTY_BASE = 1;
    /** 海洋药引：蓝色鼓形瓶 + 白色浪花。 */
    public static final int STYLE_OCEAN_BASE = 2;
    /** 根源药引：白色方瓶 + 紫色液体 + 绿色符文。 */
    public static final int STYLE_ROOT_BASE = 3;
    /** 怪力药水：橙中带红。 */
    public static final int STYLE_MIGHTY_POTION = 4;
    /** 海洋药水：蓝色带浅蓝浪花。 */
    public static final int STYLE_OCEAN_POTION = 5;
    /** 根源药水：紫中带绿。 */
    public static final int STYLE_ROOT_POTION = 6;
    /** 瓶装末影精灵。 */
    public static final int STYLE_SPRITE = 7;
    /** 喷溅药水：原版 splash_potion.png 轮廓——标准瓶身 + 右上斜折破口、无塞。 */
    public static final int STYLE_SPLASH = 8;
    /** 滞留药水：原版 lingering_potion.png 轮廓——标准瓶身 + 敞口短颈、无塞。 */
    public static final int STYLE_LINGERING = 9;

    public record Look(int rgb, int accentRgb, int style, boolean hasLiquid, boolean hasLabel, boolean hasSprite) {}

    private static final int DEFAULT_POTION_RGB = 0x3697C9;
    private static final int AZURE_LIFE_RGB = 0x38A6FF;
    private static final int AZURE_LIFE_ACCENT = 0xB6ECFF;
    private static final int ENDER_SPRITE_RGB = 0x9B4DE0;
    private static final int ENDER_SPRITE_ACCENT = 0xD8B0FF;

    // 三种药水 2D 液体贴图（*_potion_liquid.png）的主色 / 点缀色
    private static final int MIGHTY_POTION_RGB = 0xE8943C;      // 橙
    private static final int MIGHTY_POTION_ACCENT = 0xB42608;   // 红
    private static final int OCEAN_POTION_RGB = 0x1E96D0;       // 蓝
    private static final int OCEAN_POTION_ACCENT = 0x70D8F0;    // 浅蓝浪花
    private static final int ROOT_POTION_RGB = 0x8040C0;        // 紫
    private static final int ROOT_POTION_ACCENT = 0x40E0C0;     // 绿符文

    // 三种药引 2D 贴图（*_brew_base.png）的主色 / 点缀色
    private static final int MIGHTY_BASE_RGB = 0x2C3244;
    private static final int MIGHTY_BASE_ACCENT = 0x9E3040;
    private static final int OCEAN_BASE_RGB = 0x2462C8;
    private static final int OCEAN_BASE_ACCENT = 0xE8F4FF;
    private static final int ROOT_BASE_RGB = 0x6E28B0;
    private static final int ROOT_BASE_ACCENT = 0x40E0A0;

    private PlaceableBottleColors() {}

    /** 判定该物品是否属于可放置在方块上的玻璃瓶/药水/药引。 */
    public static boolean isBottle(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        return item == Items.GLASS_BOTTLE
            || item == Items.POTION
            || item == Items.SPLASH_POTION
            || item == Items.LINGERING_POTION
            || item == EndReverie.AZURE_LIFE_POTION.get()
            || item == EndReverie.MIGHTY_BREW_BASE.get()
            || item == EndReverie.OCEAN_BREW_BASE.get()
            || item == EndReverie.ROOT_BREW_BASE.get()
            || item == EndReverie.BOTTLED_ENDER_SPRITE.get();
    }

    public static Look look(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return new Look(DEFAULT_POTION_RGB, 0xFFFFFF, STYLE_STANDARD, false, false, false);
        }
        Item item = stack.getItem();
        if (item == Items.GLASS_BOTTLE) {
            return new Look(DEFAULT_POTION_RGB, 0xFFFFFF, STYLE_STANDARD, false, false, false);
        }
        if (item == EndReverie.BOTTLED_ENDER_SPRITE.get()) {
            return new Look(ENDER_SPRITE_RGB, ENDER_SPRITE_ACCENT, STYLE_SPRITE, true, true, true);
        }
        if (item == EndReverie.AZURE_LIFE_POTION.get()) {
            return new Look(AZURE_LIFE_RGB, AZURE_LIFE_ACCENT, STYLE_STANDARD, true, true, false);
        }
        if (item == EndReverie.MIGHTY_BREW_BASE.get()) {
            return new Look(MIGHTY_BASE_RGB, MIGHTY_BASE_ACCENT, STYLE_MIGHTY_BASE, true, false, false);
        }
        if (item == EndReverie.OCEAN_BREW_BASE.get()) {
            return new Look(OCEAN_BASE_RGB, OCEAN_BASE_ACCENT, STYLE_OCEAN_BASE, true, false, false);
        }
        if (item == EndReverie.ROOT_BREW_BASE.get()) {
            return new Look(ROOT_BASE_RGB, ROOT_BASE_ACCENT, STYLE_ROOT_BASE, true, false, false);
        }
        if (item == Items.POTION || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) {
            // 同为药水，但喷溅 / 滞留用不同瓶型，放置后一眼可辨
            int style = item == Items.SPLASH_POTION ? STYLE_SPLASH
                : item == Items.LINGERING_POTION ? STYLE_LINGERING : STYLE_STANDARD;
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            String key = contents == null ? "" : contents.potion()
                .flatMap(h -> h.unwrapKey().map(k -> k.identifier().toString())).orElse("");
            if (key.equals("end_reverie:mighty_potion")) {
                return new Look(MIGHTY_POTION_RGB, MIGHTY_POTION_ACCENT, style == STYLE_STANDARD ? STYLE_MIGHTY_POTION : style, true, true, false);
            }
            if (key.equals("end_reverie:ocean_potion")) {
                return new Look(OCEAN_POTION_RGB, OCEAN_POTION_ACCENT, style == STYLE_STANDARD ? STYLE_OCEAN_POTION : style, true, true, false);
            }
            if (key.equals("end_reverie:root_potion")) {
                return new Look(ROOT_POTION_RGB, ROOT_POTION_ACCENT, style == STYLE_STANDARD ? STYLE_ROOT_POTION : style, true, true, false);
            }
            int color = contents != null ? contents.getColorOr(DEFAULT_POTION_RGB) : DEFAULT_POTION_RGB;
            color &= 0x00FFFFFF;
            return new Look(color, lighten(color), style, true, true, false);
        }
        return new Look(DEFAULT_POTION_RGB, 0xFFFFFF, STYLE_STANDARD, true, true, false);
    }

    /** 由主色生成一个同色系浅色点缀，普通药水的液面高光与封蜡环用。 */
    private static int lighten(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return ((r + (255 - r) / 2) << 16) | ((g + (255 - g) / 2) << 8) | (b + (255 - b) / 2);
    }
}
