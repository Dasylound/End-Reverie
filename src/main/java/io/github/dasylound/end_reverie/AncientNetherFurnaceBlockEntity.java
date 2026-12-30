package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 末狱亘古之炉方块实体：界面与数据同步全部继承原版 AbstractFurnaceBlockEntity，
 * 只改两件事：
 * 1) 燃料槽只认龙息瓶（1 瓶燃 700 tick，可烧炼 3.5 件材料，换料时留半程余温）；
 * 2) 配方表 = 亘古之炉专属烧炼配方 + 原版熔炼表（粗地狱铁→龙息铁锭、生龙鳞锭→龙鳞锭）。
 */
public class AncientNetherFurnaceBlockEntity extends AbstractFurnaceBlockEntity {

    /** 1 瓶龙息烧 3.5 个原料：原版熔炼 200 tick/件 × 3.5 = 700 tick，换原料时还有 100 tick 余火可续。 */
    public static final int DRAGON_BREATH_BURN_TICKS = 200 * 3 + 100;

    private static final RecipeManager.CachedCheck<SingleRecipeInput, SmeltingRecipe> VANILLA_CHECK =
        RecipeManager.createCheck(RecipeType.SMELTING);
    private static RecipeManager.CachedCheck<SingleRecipeInput, SmeltingRecipe> ancientCheck;

    public AncientNetherFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.ANCIENT_NETHER_FURNACE_BE.get(), pos, state, RecipeType.SMELTING);
    }

    private static RecipeHolder<? extends AbstractCookingRecipe> findRecipe(
            SingleRecipeInput input, ServerLevel level) {
        if (ancientCheck == null) {
            ancientCheck = RecipeManager.createCheck(EndReverie.ANCIENT_FURNACE_SMELTING.get());
        }
        RecipeHolder<SmeltingRecipe> ancient = ancientCheck.getRecipeFor(input, level).orElse(null);
        return ancient != null ? ancient : VANILLA_CHECK.getRecipeFor(input, level).orElse(null);
    }

    /** 只有龙息瓶能当燃料，任何原版燃料（煤、木炭、岩浆桶、木板等）燃烧时长都为 0。 */
    @Override
    protected int getBurnDuration(FuelValues values, ItemStack stack) {
        return stack.is(Items.DRAGON_BREATH) ? DRAGON_BREATH_BURN_TICKS : 0;
    }

    /** 兜底所有放入路径（GUI、漏斗、配方书）：燃料槽只收龙息瓶。 */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == 1) return stack.is(Items.DRAGON_BREATH);
        return super.canPlaceItem(slot, stack);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot == 1 && !stack.isEmpty() && !stack.is(Items.DRAGON_BREATH)) return;
        super.setItem(slot, stack);
    }

    /** 服务端每 tick：流程与原版 AbstractFurnaceBlockEntity.serverTick 一致，配方查询换成双表。 */
    public static void tick(ServerLevel level, BlockPos pos, BlockState state,
                            AncientNetherFurnaceBlockEntity be) {
        boolean wasLit = be.dataAccess.get(DATA_LIT_TIME) > 0;
        boolean changed = false;
        if (wasLit) {
            be.dataAccess.set(DATA_LIT_TIME, be.dataAccess.get(DATA_LIT_TIME) - 1);
        }

        ItemStack fuel = be.getItem(1);
        ItemStack input = be.getItem(0);
        boolean hasInput = !input.isEmpty();
        boolean hasFuel = !fuel.isEmpty();
        SingleRecipeInput single = new SingleRecipeInput(input);
        RecipeHolder<? extends AbstractCookingRecipe> recipe =
            hasInput ? findRecipe(single, level) : null;
        boolean lit = be.dataAccess.get(DATA_LIT_TIME) > 0;

        if (lit || (hasFuel && hasInput)) {
            if (!lit && canBurn(recipe, single, be, level)) {
                int burn = be.getBurnDuration(level.fuelValues(), fuel);
                if (burn > 0) {
                    be.dataAccess.set(DATA_LIT_TIME, burn);
                    be.dataAccess.set(DATA_LIT_DURATION, burn);
                    lit = true;
                    Item item = fuel.getItem();
                    fuel.shrink(1);
                    if (fuel.isEmpty()) be.setItem(1, item.getCraftingRemainder());
                }
            }
            if (lit && canBurn(recipe, single, be, level)) {
                int progress = be.dataAccess.get(DATA_COOKING_PROGRESS) + 1;
                be.dataAccess.set(DATA_COOKING_PROGRESS, progress);
                int total = recipe == null ? 200 : recipe.value().cookingTime();
                if (progress >= be.dataAccess.get(DATA_COOKING_TOTAL_TIME)) {
                    be.dataAccess.set(DATA_COOKING_PROGRESS, 0);
                    be.dataAccess.set(DATA_COOKING_TOTAL_TIME, total);
                    if (burn(recipe, single, be, level)) {
                        be.setRecipeUsed(recipe);
                    }
                    changed = true;
                }
                if (be.dataAccess.get(DATA_LIT_TIME) % 16 == 0) {
                    level.sendParticles(ParticleTypes.PORTAL,
                        pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        3, 0.16, 0.22, 0.16, 0.01);
                }
            } else {
                be.dataAccess.set(DATA_COOKING_PROGRESS, 0);
            }
        } else if (be.dataAccess.get(DATA_COOKING_PROGRESS) > 0) {
            be.dataAccess.set(DATA_COOKING_PROGRESS,
                Math.max(0, be.dataAccess.get(DATA_COOKING_PROGRESS) - 2));
        }

        if (wasLit != lit) {
            changed = true;
            state = state.setValue(AncientNetherFurnaceBlock.LIT, lit);
            level.setBlock(pos, state, 3);
        }
        if (changed) {
            setChanged(level, pos, state);
        }
    }

    private static boolean canBurn(RecipeHolder<? extends AbstractCookingRecipe> recipe,
                                   SingleRecipeInput input, AncientNetherFurnaceBlockEntity be,
                                   ServerLevel level) {
        if (recipe == null) return false;
        ItemStack out = recipe.value().assemble(input, level.registryAccess());
        if (out.isEmpty()) return false;
        ItemStack slotOut = be.getItem(2);
        if (slotOut.isEmpty()) return true;
        return ItemStack.isSameItem(slotOut, out) && slotOut.getCount() < out.getMaxStackSize();
    }

    private static boolean burn(RecipeHolder<? extends AbstractCookingRecipe> recipe,
                                SingleRecipeInput input, AncientNetherFurnaceBlockEntity be,
                                ServerLevel level) {
        if (!canBurn(recipe, input, be, level)) return false;
        ItemStack out = recipe.value().assemble(input, level.registryAccess());
        ItemStack slotOut = be.getItem(2);
        if (slotOut.isEmpty()) be.setItem(2, out.copy());
        else if (ItemStack.isSameItem(slotOut, out)) slotOut.grow(1);
        be.getItem(0).shrink(1);
        return true;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.end_reverie.ancient_nether_furnace");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new AncientNetherFurnaceMenu(containerId, inventory, this, this.dataAccess);
    }
}
