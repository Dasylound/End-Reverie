package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/**
 * 炼狱厨子的方块实体：一套特殊熔炉。
 *
 * 规则（用户确认）：
 * - 输入格（槽 0）和燃料格（槽 1）在点火瞬间永久锁定种类：点火前随意放入/取出不会锁，
 *   点火后该厨子永远只能使用这种输入与这种燃料，取出、烧完、拆掉重放或重启也不会解锁。
 * - 不同厨子的锁定各自独立，互不影响。
 * - 输出格（槽 2）不锁。
 * - 火一旦点燃不会熄灭：点燃后燃烧计时被锁在满值，永不走到“消耗燃料重燃”的分支，
 *   因此燃料不会减少、火焰常亮、配方持续熔炼。
 * - GUI 直接复用原版熔炉（原版 FurnaceMenu / FurnaceScreen），配方走原版熔炼表 + 厨子专用配方表。
 *
 * 实现说明：继承原版 AbstractFurnaceBlockEntity（自带配方匹配、经验、比较器、数据同步），
 * 只覆写 canPlaceItem 做种类锁定、createMenu 指向原版熔炉菜单；燃烧不灭由 InfernalChefBlock
 * 的自定义 ticker 每 tick 把 litTimeRemaining 锁回满值实现（见该类 tick）。
 */
public class InfernalChefBlockEntity extends AbstractFurnaceBlockEntity {

    /** 燃烧锁定的时长（tick）。满值即可，仅用于 GUI 火焰条显示；实际永不递减到 0。 */
    public static final int LIT_LOCKED = 32000;

    /** 输入格与燃料格永久锁定的物品注册名（空串=尚未锁定）。每个方块实体各存一份，互不影响。 */
    private static final String NBT_LOCKED_ITEM = "lockedItem";
    private static final String NBT_LOCKED_FUEL = "lockedFuel";
    private String lockedItemId = "";
    private String lockedFuelId = "";

    public InfernalChefBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.INFERNAL_CHEF_BE.get(), pos, state, RecipeType.SMELTING);
    }

    /** 原版熔炼表缓存；与厨子专用配方一起供炼狱厨子使用。 */
    private static final net.minecraft.world.item.crafting.RecipeManager.CachedCheck<
        net.minecraft.world.item.crafting.SingleRecipeInput,
        net.minecraft.world.item.crafting.SmeltingRecipe> VANILLA_CHECK =
        net.minecraft.world.item.crafting.RecipeManager.createCheck(RecipeType.SMELTING);
    private static net.minecraft.world.item.crafting.RecipeManager.CachedCheck<
        net.minecraft.world.item.crafting.SingleRecipeInput,
        net.minecraft.world.item.crafting.SmeltingRecipe> chefCheck;

    private static net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe>
    findRecipe(net.minecraft.world.item.crafting.SingleRecipeInput input, ServerLevel level) {
        if (chefCheck == null) {
            chefCheck = net.minecraft.world.item.crafting.RecipeManager.createCheck(EndReverie.INFERNAL_CHEF_SMELTING.get());
        }
        net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.SmeltingRecipe> chef =
            chefCheck.getRecipeFor(input, level).orElse(null);
        return chef != null ? chef : VANILLA_CHECK.getRecipeFor(input, level).orElse(null);
    }

    /** 服务端每 tick：锁住火焰计时，按“厨子专用配方 + 原版熔炼表”推进烧炼。 */
    public static void tick(ServerLevel level, BlockPos pos, BlockState state, InfernalChefBlockEntity be) {
        // 已点燃（或历史点燃过）时锁住燃烧计时，使其永不耗完、永不消耗燃料。
        if (be.everLit) {
            be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME, LIT_LOCKED);
            be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_DURATION, LIT_LOCKED);
        }
        ItemStack resultBefore = be.getItem(2).copy();
        serverTickCustom(level, pos, state, be);
        // 只有烧末影水晶产出晶影泪时，烧炼完成有 15% 概率触发末影水晶级别的爆炸
        ItemStack resultAfter = be.getItem(2);
        boolean crystalCompleted = resultAfter.is(EndReverie.CRYSTAL_SHADOW_TEAR.get())
            && resultAfter.getCount() > resultBefore.getCount()
            && (resultBefore.isEmpty() || ItemStack.isSameItem(resultBefore, resultAfter));
        if (crystalCompleted && !be.isRemoved() && level.random.nextFloat() < 0.15F) {
            level.explode(null, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                6.0F, false, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        }
    }

    /** 与原版 AbstractFurnaceBlockEntity.serverTick 流程一致，仅把配方查询换成双配方表。 */
    private static void serverTickCustom(ServerLevel level, BlockPos pos, BlockState state, InfernalChefBlockEntity be) {
        boolean wasLit = be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME) > 0;
        boolean changed = false;
        if (wasLit) {
            be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME,
                be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME) - 1);
        }

        ItemStack fuel = be.getItem(1);
        ItemStack input = be.getItem(0);
        boolean hasInput = !input.isEmpty();
        boolean hasFuel = !fuel.isEmpty();
        net.minecraft.world.item.crafting.SingleRecipeInput single =
            new net.minecraft.world.item.crafting.SingleRecipeInput(input);
        net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe =
            hasInput ? findRecipe(single, level) : null;
        int maxStack = be.getMaxStackSize();
        boolean lit = be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME) > 0;

        if (lit || (hasFuel && hasInput)) {
            if (!lit && canBurn(recipe, single, maxStack, be, level)) {
                // 点火瞬间锁定当前输入与燃料的种类（点火前误放的物品不会被锁）
                be.onIgnited();
                be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME, LIT_LOCKED);
                be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_DURATION, LIT_LOCKED);
                lit = true;
                if (hasFuel) {
                    Item item = fuel.getItem();
                    fuel.shrink(1);
                    if (fuel.isEmpty()) be.setItem(1, item.getCraftingRemainder());
                }
            }
            if (lit && canBurn(recipe, single, maxStack, be, level)) {
                int progress = be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS) + 1;
                be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS, progress);
                if (progress >= be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_COOKING_TOTAL_TIME)) {
                    be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS, 0);
                    int totalTime = recipe == null ? 200 : recipe.value().cookingTime();
                    be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_COOKING_TOTAL_TIME, totalTime);
                    if (burn(recipe, single, maxStack, be, level)) {
                        be.setRecipeUsed(recipe);
                    }
                    changed = true;
                }
            } else {
                be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS, 0);
            }
        } else if (be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS) > 0) {
            be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS,
                Math.max(0, be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS) - 2));
        }

        if (wasLit != lit) {
            changed = true;
            state = state.setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT, lit);
            level.setBlock(pos, state, 3);
        }
        if (changed) {
            setChanged(level, pos, state);
        }
    }

    private static boolean canBurn(
        net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe,
        net.minecraft.world.item.crafting.SingleRecipeInput input, int maxStack, InfernalChefBlockEntity be, ServerLevel level) {
        if (recipe == null) return false;
        ItemStack out = recipe.value().assemble(input, level.registryAccess());
        if (out.isEmpty()) return false;
        ItemStack slotOut = be.getItem(2);
        if (slotOut.isEmpty()) return true;
        return ItemStack.isSameItem(slotOut, out) && slotOut.getCount() < out.getMaxStackSize();
    }

    private static boolean burn(
        net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe,
        net.minecraft.world.item.crafting.SingleRecipeInput input, int maxStack, InfernalChefBlockEntity be, ServerLevel level) {
        if (!canBurn(recipe, input, maxStack, be, level)) return false;
        ItemStack out = recipe.value().assemble(input, level.registryAccess());
        ItemStack slotOut = be.getItem(2);
        if (slotOut.isEmpty()) be.setItem(2, out.copy());
        else if (ItemStack.isSameItem(slotOut, out)) slotOut.grow(1);
        // 湿海绵 + 空桶：保留原版熔炉的燃料桶转化
        if (be.getItem(0).is(net.minecraft.world.level.block.Blocks.WET_SPONGE.asItem())
            && !be.getItem(1).isEmpty() && be.getItem(1).is(net.minecraft.world.item.Items.BUCKET)) {
            be.setItem(1, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        }
        be.getItem(0).shrink(1);
        return true;
    }

    /** 是否曾经点燃过（一旦点燃，永久保持）。 */
    private boolean everLit = false;

    public boolean isEverLit() {
        return everLit;
    }

    /** 点火瞬间把当前输入格与燃料格的种类定死；点火前放入/取出都不记录锁定。 */
    private void onIgnited() {
        everLit = true;
        if (lockedItemId.isEmpty()) {
            lockedItemId = BuiltInRegistries.ITEM.getKey(getItem(0).getItem()).toString();
        }
        if (lockedFuelId.isEmpty()) {
            lockedFuelId = BuiltInRegistries.ITEM.getKey(getItem(1).getItem()).toString();
        }
        setChanged();
    }

    /** GUI 标题。 */
    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.end_reverie.infernal_chef");
    }

    @Override
    protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);
        this.everLit = input.getBooleanOr("everLit", false);
        this.lockedItemId = input.getStringOr(NBT_LOCKED_ITEM, "");
        this.lockedFuelId = input.getStringOr(NBT_LOCKED_FUEL, "");
        if (this.everLit) {
            this.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME, LIT_LOCKED);
            this.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_DURATION, LIT_LOCKED);
        }
    }

    @Override
    protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("everLit", this.everLit);
        output.putString(NBT_LOCKED_ITEM, this.lockedItemId);
        output.putString(NBT_LOCKED_FUEL, this.lockedFuelId);
    }

    /**
     * 拆掉方块时，把锁定数据写进掉落物物品的 BLOCK_ENTITY_DATA 组件。
     * 重新放置时原版 BlockItem 会调用 TypedEntityData.loadInto -> loadCustomOnly -> loadAdditional，
     * 从而恢复这两个锁定字段（配合战利品表的 copy_components）。
     */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (lockedItemId.isEmpty() && lockedFuelId.isEmpty()) return;
        CompoundTag tag = new CompoundTag();
        tag.putString(NBT_LOCKED_ITEM, lockedItemId);
        tag.putString(NBT_LOCKED_FUEL, lockedFuelId);
        builder.set(DataComponents.BLOCK_ENTITY_DATA,
            TypedEntityData.of(EndReverie.INFERNAL_CHEF_BE.get(), tag));
    }

    /**
     * 该槽是否已锁定为指定物品种类（供 GUI 槽位和漏斗等共同调用）。
     * 尚未锁定或传入空栈时返回 true。
     */
    public boolean matchesSlotLock(int slot, ItemStack stack) {
        if (stack.isEmpty()) return true;
        String locked = slot == 0 ? lockedItemId : (slot == 1 ? lockedFuelId : "");
        if (locked.isEmpty()) return true;
        Identifier id = Identifier.tryParse(locked);
        if (id == null) return false;
        java.util.Optional<net.minecraft.core.Holder.Reference<Item>> held = BuiltInRegistries.ITEM.get(id);
        return held.isPresent() && stack.getItem() == held.get().value();
    }

    /**
     * 种类锁定：输入格（0）与燃料格（1）在点火瞬间锁定种类，
     * 取出、烧完、拆掉重放都不能换（烧过粗铁就只能烧粗铁；点过煤就只能烧煤）。
     * 输出格（2）保持原版逻辑（不可手动放入）。
     * 注意：原版 AbstractFurnaceMenu 的槽位不调用 canPlaceItem，GUI 侧的拦截在 InfernalChefMenu 里。
     */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return super.canPlaceItem(slot, stack) && matchesSlotLock(slot, stack);
    }

    /**
     * 所有放入路径（GUI、漏斗、配方书）的兜底校验：已锁定的槽遇到不同种类的物品直接拒绝写入。
     * 仅在点火之后才记录新锁，避免点火前误放的物品被永久锁死。
     */
    @Override
    public void setItem(int slot, ItemStack stack) {
        if ((slot == 0 || slot == 1) && !stack.isEmpty()) {
            if (!matchesSlotLock(slot, stack)) return;
            if (everLit) {
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                boolean changed = false;
                if (slot == 0 && lockedItemId.isEmpty()) {
                    lockedItemId = id;
                    changed = true;
                } else if (slot == 1 && lockedFuelId.isEmpty()) {
                    lockedFuelId = id;
                    changed = true;
                }
                if (changed) setChanged();
            }
        }
        super.setItem(slot, stack);
    }

    /** GUI 用自定义熔炉菜单（套原版熔炉逻辑），容器与数据数组都来自本 BE。 */
    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new InfernalChefMenu(containerId, inventory, this, this.dataAccess);
    }
}
