package io.github.dasylound.end_reverie;

import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.event.brewing.PotionBrewEvent;

/**
 * 药引按瓶消耗：1 瓶药引只换 1 瓶对应药水。
 *
 * 原版酿造台一轮 doBrew 会把 0~2 三个槽里所有匹配的粗制药水一起混合，
 * 结束后只扣 1 个材料；对本模组的海洋 / 怪力 / 根源药引来说，这等于 1 瓶药引
 * 同时酿出 3 瓶药水。Forge 的 PotionBrewEvent.Post 在原版扣材料之前触发
 * （见 BrewingStandBlockEntity#doBrew），因此这里重排本次酿造结果：
 *   参与槽位数 N（粗制药水 + 已转换的模组药水），药引原数量 M，
 *   保留 keep = min(N, M) 瓶药水，其余槽退回粗制药水，
 *   药引数量改写为 (M - keep) + 1，随后原版自带的 shrink(1) 正好扣掉这一瓶。
 *
 * 例：3 瓶粗制 + 1 瓶药引 → 1 瓶药水 + 2 瓶粗制，药引耗尽。
 *     3 瓶粗制 + 3 瓶药引 → 3 瓶药水，药引耗尽。
 *     1 瓶粗制 + 3 瓶药引 → 1 瓶药水，剩 2 瓶药引。
 */
public final class PotionBrewFixEvents {
    private PotionBrewFixEvents() {}

    public static void onBrewed(PotionBrewEvent.Post event) {
        ItemStack ingredient = event.getItem(3);
        if (ingredient.isEmpty()) return;
        int length = Math.min(3, event.getLength());

        // 1) 目标药水：优先从槽内已转换出的模组药水判断，否则按药引材料判断。
        Holder<Potion> target = null;
        for (int i = 0; i < length && target == null; i++) {
            ItemStack slot = event.getItem(i);
            if (isPotionItem(slot)) {
                target = modPotionOf(slot.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY));
            }
        }
        if (target == null) target = potionForBase(ingredient);
        if (target == null) return;

        // 2) 统计参与槽位（粗制药水或目标药水）与已转换数量。
        int participating = 0;
        int converted = 0;
        for (int i = 0; i < length; i++) {
            ItemStack slot = event.getItem(i);
            if (!isPotionItem(slot)) continue;
            PotionContents contents = slot.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            if (contents.is(Potions.AWKWARD)) {
                participating++;
            } else if (contents.is(target)) {
                participating++;
                converted++;
            }
        }
        if (participating == 0) return;

        // 3) 一瓶药引只换一瓶药水。
        int ingredientCount = ingredient.getCount(); // Post 触发时原版尚未 shrink(1)
        int keep = Math.min(participating, ingredientCount);
        int remaining = ingredientCount - keep;

        int kept = 0;
        for (int i = 0; i < length; i++) {
            ItemStack slot = event.getItem(i);
            if (!isPotionItem(slot)) continue;
            PotionContents contents = slot.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            boolean awkward = contents.is(Potions.AWKWARD);
            boolean ours = contents.is(target);
            if (!awkward && !ours) continue;
            if (kept < keep) {
                if (awkward) event.setItem(i, PotionContents.createItemStack(slot.getItem(), target));
                kept++;
            } else if (ours) {
                event.setItem(i, PotionContents.createItemStack(slot.getItem(), Potions.AWKWARD));
            }
        }

        // Post 返回后原版会对同一 ItemStack 执行 shrink(1)：+1 预留给那一次消耗。
        ingredient.setCount(remaining + 1);

        if (converted > keep || converted == 0) {
            EndReverie.logInfo("[PotionBrewFix] " + ingredient.getItem() + " x" + ingredientCount
                + " -> keep " + keep + " potion(s), " + remaining + " base left, rolled back "
                + Math.max(0, converted - keep) + " over-brewed slot(s)");
        }
    }

    private static boolean isPotionItem(ItemStack stack) {
        return stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION);
    }

    private static Holder<Potion> modPotionOf(PotionContents contents) {
        Optional<Holder<Potion>> holder = EndReverie.OCEAN_POTION.getHolder();
        if (holder.isPresent() && contents.is(holder.get())) return holder.get();
        holder = EndReverie.MIGHTY_POTION.getHolder();
        if (holder.isPresent() && contents.is(holder.get())) return holder.get();
        holder = EndReverie.ROOT_POTION.getHolder();
        if (holder.isPresent() && contents.is(holder.get())) return holder.get();
        return null;
    }

    private static Holder<Potion> potionForBase(ItemStack ingredient) {
        if (ingredient.is(EndReverie.OCEAN_BREW_BASE.get())) return EndReverie.OCEAN_POTION.getHolder().orElse(null);
        if (ingredient.is(EndReverie.MIGHTY_BREW_BASE.get())) return EndReverie.MIGHTY_POTION.getHolder().orElse(null);
        if (ingredient.is(EndReverie.ROOT_BREW_BASE.get())) return EndReverie.ROOT_POTION.getHolder().orElse(null);
        return null;
    }
}
