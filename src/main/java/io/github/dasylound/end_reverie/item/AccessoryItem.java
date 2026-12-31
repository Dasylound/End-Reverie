package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.AccessoryType;
import net.minecraft.world.item.Item;

/**
 * 饰品物品基类：声明饰品类别（佩戴位置），可放入背包界面的饰品槽。
 * 佩戴后的人物外观由 {@code AccessoryRenderLayer} 按类别渲染。
 */
public class AccessoryItem extends Item {

    private final AccessoryType accessoryType;

    public AccessoryItem(AccessoryType accessoryType, Properties properties) {
        super(properties);
        this.accessoryType = accessoryType;
    }

    public AccessoryType getAccessoryType() {
        return this.accessoryType;
    }
}
