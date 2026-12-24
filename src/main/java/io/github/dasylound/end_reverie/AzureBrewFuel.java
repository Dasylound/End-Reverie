package io.github.dasylound.end_reverie;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 苍蓝生命药水的燃料门槛：酿造台的燃料是全局标签判定的（ItemTags.BREWING_FUEL），
 * 1.21.11 的 IBrewingRecipe 又拿不到燃料槽，所以在 serverTick 头部做一次拦截。
 *
 * 这里用弱引用表记住「这台酿造台最近一次看到的燃料种类」，因为燃料一被消耗就会
 * 变成抽象的 fuel 数值（20 次酿造），燃料槽可能已空，不能只看当前槽位。
 * 只影响材料槽放着都蓝眼眸的酿造台，原版药水与烈焰粉的正常酿造完全不动。
 */
public final class AzureBrewFuel {
    private static final Map<BrewingStandBlockEntity, Boolean> SHADOW_FUEL = new WeakHashMap<>();

    private AzureBrewFuel() {}

    /** 返回 true 时应当取消本次 serverTick（燃料不是影化粉）。 */
    public static boolean shouldBlockTick(BrewingStandBlockEntity stand) {
        ItemStack fuelStack = stand.getItem(4);
        if (fuelStack.is(EndReverie.SHADOW_POWDER.get())) {
            SHADOW_FUEL.put(stand, Boolean.TRUE);
        } else if (fuelStack.is(Items.BLAZE_POWDER)) {
            SHADOW_FUEL.put(stand, Boolean.FALSE);
        }

        boolean shadow = SHADOW_FUEL.getOrDefault(stand, Boolean.FALSE);
        return stand.getItem(3).is(EndReverie.AZURE_EYES.get()) && !shadow;
    }
}
