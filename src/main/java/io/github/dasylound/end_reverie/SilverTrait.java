package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;

/**
 * 银特质：银粉临时附魔到普通工具/盔甲上的状态。
 *
 * 用自定义数据组件在物品上存一个「到期游戏时间」（绝对 tick）。
 * 当前游戏时间 < 到期时间时特质生效，之后自然失效（不主动移除组件）。
 * 工具效果：抑制吸血 + 对吸血鬼加伤；盔甲效果：反伤 + 伤害吸收 + 降低吸血鬼攻击欲望。
 * 蓝白色光效由客户端 mixin 读取本组件决定。
 */
public final class SilverTrait {

    /** 银特质持续时间：30 秒 = 600 tick */
    public static final int DURATION_TICKS = 600;

    /** 存到期游戏时间的组件类型（在 EndReverie 中注册到 DATA_COMPONENT_TYPE 注册表） */
    public static final DataComponentType<Long> TYPE = DataComponentType.<Long>builder()
        .persistent(Codec.LONG)
        .networkSynchronized(ByteBufCodecs.VAR_LONG)
        .build();

    /** 给物品附上银特质：到期时间 = 当前游戏时间 + 30 秒 */
    public static void apply(ItemStack stack, LevelAccessor level) {
        stack.set(TYPE, level.getGameTime() + DURATION_TICKS);
    }

    /** 物品的银特质是否仍在生效 */
    public static boolean isActive(ItemStack stack, LevelAccessor level) {
        Long expiry = stack.get(TYPE);
        return expiry != null && level.getGameTime() < expiry;
    }

    /** 物品是否带银特质组件（不管是否过期，用于渲染判断是否需要清理） */
    public static boolean hasComponent(ItemStack stack) {
        return stack.has(TYPE);
    }

    private SilverTrait() {}
}
