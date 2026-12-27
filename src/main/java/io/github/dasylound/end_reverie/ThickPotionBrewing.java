package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.event.brewing.BrewingRecipeRegisterEvent;

/**
 * 晶影泪炼制浓稠药水：酿造台里 浓稠药水 + 晶影泪 → 火药，每 1 瓶浓稠药水固定产出 1 个火药。
 * 炼制完成的瞬间固定触发爆炸（不是概率），威力 = 0.4 倍末影水晶爆炸 × 本次炼成的浓稠药水数量
 * （酿造台最多同时 3 瓶，即最高 1.2 倍；末影水晶爆炸威力为 6.0，所以每瓶威力 2.4）。
 */
public final class ThickPotionBrewing implements IBrewingRecipe {
    /** 末影水晶爆炸威力。 */
    private static final float END_CRYSTAL_POWER = 6.0F;
    /** 每 1 个浓稠药水对应的爆炸倍数。 */
    private static final float POWER_MULTIPLIER_PER_POTION = 0.4F;

    /** doBrew 是一次完整炼制，用 ThreadLocal 在 HEAD 与 RETURN 之间传递本次参与炼制的浓稠药水数量。 */
    private static final ThreadLocal<Integer> PENDING_THICK_POTION_COUNT = ThreadLocal.withInitial(() -> 0);

    private ThickPotionBrewing() {}

    public static void register(BrewingRecipeRegisterEvent event) {
        event.addRecipe(new ThickPotionBrewing());
    }

    private static boolean isThickPotion(ItemStack stack) {
        return stack.is(Items.POTION)
            && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.THICK);
    }

    @Override
    public boolean isInput(ItemStack input) {
        return isThickPotion(input);
    }

    @Override
    public boolean isIngredient(ItemStack ingredient) {
        return ingredient.is(EndReverie.CRYSTAL_SHADOW_TEAR.get());
    }

    @Override
    public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
        if (!isIngredient(ingredient)) return ItemStack.EMPTY;
        if (isInput(input)) {
            return new ItemStack(Items.GUNPOWDER);
        }
        // 材料是本模组的，但这一槽不是浓稠药水：原样保留，避免酿造台清空其它槽
        return input;
    }

    /** 酿造台 doBrew 开始前调用：若材料是晶影泪，记录本次会被炼成火药的浓稠药水数量。 */
    public static void onBrewStart(NonNullList<ItemStack> items) {
        int count = 0;
        if (items.get(3).is(EndReverie.CRYSTAL_SHADOW_TEAR.get())) {
            for (int i = 0; i < 3; i++) {
                if (isThickPotion(items.get(i))) {
                    count++;
                }
            }
        }
        PENDING_THICK_POTION_COUNT.set(count);
    }

    /** 酿造台 doBrew 结束后调用：固定触发爆炸，每有 1 个浓稠药水触发 0.4 倍末影水晶爆炸。 */
    public static void onBrewFinished(Level level, BlockPos pos) {
        int count = PENDING_THICK_POTION_COUNT.get();
        PENDING_THICK_POTION_COUNT.set(0);
        if (count <= 0 || !(level instanceof ServerLevel serverLevel)) return;
        float power = END_CRYSTAL_POWER * POWER_MULTIPLIER_PER_POTION * count;
        serverLevel.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
            power, false, Level.ExplosionInteraction.BLOCK);
    }
}
