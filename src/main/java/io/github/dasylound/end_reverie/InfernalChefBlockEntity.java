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
 * - 输入格（槽 0）和燃料格（槽 1）都永久锁定种类：第一次放入某种物品后，
 *   该厨子永远只能使用这种输入与这种燃料，即使取出、烧完、拆掉重放或重启也不会解锁。
 * - 不同厨子的锁定各自独立，互不影响。
 * - 输出格（槽 2）不锁。
 * - 火一旦点燃不会熄灭：点燃后燃烧计时被锁在满值，永不走到“消耗燃料重燃”的分支，
 *   因此燃料不会减少、火焰常亮、配方持续熔炼。
 * - GUI 直接复用原版熔炉（原版 FurnaceMenu / FurnaceScreen），配方走原版熔炼表。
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

    /** 服务端每 tick：在调用原版熔炉逻辑之前，把已点燃的炉子燃烧计时锁回满值。 */
    public static void tick(ServerLevel level, BlockPos pos, BlockState state, InfernalChefBlockEntity be) {
        // 已点燃（或历史点燃过）时锁住燃烧计时，使其永不耗完、永不消耗燃料。
        if (be.everLit) {
            be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME, LIT_LOCKED);
            be.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_DURATION, LIT_LOCKED);
        }
        AbstractFurnaceBlockEntity.serverTick(level, pos, state, be);
        // 原版逻辑在“有燃料 + 有输入且可熔炼”时会点燃，检测首次点燃并记录。
        if (!be.everLit && be.dataAccess.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME) > 0) {
            be.everLit = true;
            be.setChanged();
        }
    }

    /** 是否曾经点燃过（一旦点燃，永久保持）。 */
    private boolean everLit = false;

    public boolean isEverLit() {
        return everLit;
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
     * 种类锁定：输入格（0）与燃料格（1）都永久锁定第一次放入的物品种类，
     * 取出、烧完、拆掉重放都不能换（烧过粗铁就只能烧粗铁；点过煤就只能烧煤）。
     * 输出格（2）保持原版逻辑（不可手动放入）。
     * 注意：原版 AbstractFurnaceMenu 的槽位不调用 canPlaceItem，GUI 侧的拦截在 InfernalChefMenu 里。
     */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return super.canPlaceItem(slot, stack) && matchesSlotLock(slot, stack);
    }

    /**
     * 输入格/燃料格真正放入物品时写入锁定种类，并作为所有放入路径（GUI、漏斗、配方书）的兜底校验：
     * 已锁定的槽遇到不同种类的物品直接拒绝写入。
     */
    @Override
    public void setItem(int slot, ItemStack stack) {
        if ((slot == 0 || slot == 1) && !stack.isEmpty()) {
            if (!matchesSlotLock(slot, stack)) return;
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
        super.setItem(slot, stack);
    }

    /** GUI 用自定义熔炉菜单（套原版熔炉逻辑），容器与数据数组都来自本 BE。 */
    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new InfernalChefMenu(containerId, inventory, this, this.dataAccess);
    }
}
