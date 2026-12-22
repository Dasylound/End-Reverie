package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * 客户端辅助：判断一个 ItemStack 当前是否带「活跃银特质」（用于光效渲染）。
 * 银特质到期时间存的是绝对游戏时间，客户端读当前 level 的 gameTime 比较。
 */
public final class SilverGlintClient {

    /** 该物品是否带活跃银特质（光效应为蓝白） */
    public static boolean isSilverActive(ItemStack stack) {
        Long expiry = stack.get(SilverTrait.TYPE);
        if (expiry == null || Minecraft.getInstance().level == null) {
            return false;
        }
        return Minecraft.getInstance().level.getGameTime() < expiry;
    }

    private SilverGlintClient() {}
}
