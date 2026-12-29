package io.github.dasylound.end_reverie;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 影化粉的燃料门槛：酿造台的燃料是全局标签判定的（ItemTags.BREWING_FUEL），
 * 1.21.11 的 IBrewingRecipe 又拿不到燃料槽，所以在 serverTick 头部做一次拦截。
 *
 * 规则（双向闸门，由标签 {@link EndReverie#SHADOW_FUEL_INGREDIENTS} 决定白名单）：
 * - 影化粉燃料 / 影化粉提供的燃料次数，只能用于白名单里的本模组酿造材料；
 *   拿它去炼地狱疣、火药、红石等原版药水材料时整次 tick 不执行，燃料也不会被消耗。
 * - 白名单里的材料反过来只认影化粉，烈焰粉点不着本模组的药水。
 * - 烈焰粉 + 原版材料：原版行为完全不变。
 *
 * 用弱引用表记住「当前这 20 次燃料额度来自哪种粉」，因为燃料一被消耗就变成
 * 抽象的 fuel 数值，燃料槽可能已空，甚至被换成了另一种粉（额度没用完时不会消耗槽内物品）。
 * 以后新增本模组药水，只要把新酿造材料写进 shadow_fuel_ingredients 标签即可，无需改这里。
 */
public final class ShadowBrewFuel {
    private static final Map<BrewingStandBlockEntity, Boolean> SHADOW_FUEL = new WeakHashMap<>();

    private ShadowBrewFuel() {}

    /**
     * 返回 true 时应当取消本次 serverTick。
     * fuel / brewTime 由 {@link io.github.dasylound.end_reverie.accessor.BrewingStandAccessor} 提供。
     */
    public static boolean shouldBlockTick(BrewingStandBlockEntity stand, int fuel, int brewTime) {
        ItemStack fuelStack = stand.getItem(4);
        // 本 tick 原版会消耗燃料槽物品充出 20 次额度：此刻记录额度真正来自哪种粉。
        if (fuel <= 0 && fuelStack.is(ItemTags.BREWING_FUEL)) {
            SHADOW_FUEL.put(stand, fuelStack.is(EndReverie.SHADOW_POWDER.get()));
        }

        boolean shadow = SHADOW_FUEL.getOrDefault(stand, Boolean.FALSE);
        ItemStack ingredient = stand.getItem(3);

        // 无材料或已有酿造在进行：交给原版自己收尾 / 取消，避免冻结 brewTime。
        if (ingredient.isEmpty() || brewTime > 0) {
            return false;
        }

        // 海洋 / 怪力 / 根源药引是本模组通用药引：烈焰粉、影化粉两种燃料都允许使用，
        // 避免因燃料归属被拦导致整次酿造不启动。
        if (ingredient.is(EndReverie.OCEAN_BREW_BASE.get())
            || ingredient.is(EndReverie.MIGHTY_BREW_BASE.get())
            || ingredient.is(EndReverie.ROOT_BREW_BASE.get())) {
            return false;
        }

        // 燃料种类与材料归属必须匹配：影化粉 ↔ 本模组材料，烈焰粉 ↔ 原版材料。
        return ingredient.is(EndReverie.SHADOW_FUEL_INGREDIENTS) != shadow;
    }
}
