package io.github.dasylound.end_reverie;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.GrindstoneEvent;

/**
 * 砂轮配方事件：用 Forge 官方的 GrindstoneEvent 设置输出，
 * 绕过原版「每槽只能 1 个」的限制。
 *
 * 配方（顺序无关）：
 *   骨头 ×2 + 燧石 ×1  ->  活髓之柄 ×1
 */
public final class GrindstoneEvents {
    private GrindstoneEvents() {}

    public static void onGrindstonePlace(GrindstoneEvent.OnPlaceItem event) {
        ItemStack top = event.getTopItem();
        ItemStack bottom = event.getBottomItem();

        // 活髓之柄：2 骨头 + 1 燧石
        if (matches(top, bottom, Items.BONE, 2, Items.FLINT, 1)) {
            event.setOutput(EndReverie.LIVING_MARROW_HANDLE.get().getDefaultInstance());
        }
    }

    /** 判断两个槽是否正好是给定的物品与数量组合（顺序无关）。 */
    private static boolean matches(ItemStack a, ItemStack b,
                                   Item itemA, int countA, Item itemB, int countB) {
        return (a.getItem() == itemA && a.getCount() == countA
                && b.getItem() == itemB && b.getCount() == countB)
            || (a.getItem() == itemB && a.getCount() == countB
                && b.getItem() == itemA && b.getCount() == countA);
    }
}
