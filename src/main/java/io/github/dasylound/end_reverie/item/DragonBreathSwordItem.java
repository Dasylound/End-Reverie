package io.github.dasylound.end_reverie.item;

import net.minecraft.world.item.Item;

/**
 * 龙息剑：龙骨为柄、两枚龙息铁锭为刃、一圈龙息瓶环绕铸成。
 * 基础 15 点伤害，命中时额外附带 5 点龙息魔法伤害，耐久 1200。
 * 具体命中判定见 {@link io.github.dasylound.end_reverie.TwinTerrorEvents}。
 */
public class DragonBreathSwordItem extends Item {

    public DragonBreathSwordItem(Properties properties) {
        super(properties);
    }
}
