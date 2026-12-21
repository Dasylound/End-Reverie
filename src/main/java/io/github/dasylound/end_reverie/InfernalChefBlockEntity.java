package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/**
 * 炼狱厨子的方块实体：一套特殊熔炉。
 *
 * 规则（用户确认）：
 * - 输入格（槽 0）与燃料格（槽 1）都锁定种类：格子里已有物品后，只接受同种物品，
 *   想换种类必须先取出。输出格（槽 2）不锁。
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
        if (this.everLit) {
            this.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME, LIT_LOCKED);
            this.dataAccess.set(AbstractFurnaceBlockEntity.DATA_LIT_DURATION, LIT_LOCKED);
        }
    }

    @Override
    protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("everLit", this.everLit);
    }

    /**
     * 种类锁定：输入格（0）和燃料格（1）已有物品时，只接受同种物品。
     * 输出格（2）保持原版逻辑（不可手动放入）。
     */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (!super.canPlaceItem(slot, stack)) return false;
        if (slot == 0 || slot == 1) {
            ItemStack existing = this.getItem(slot);
            if (!existing.isEmpty() && existing.getItem() != stack.getItem()) {
                return false;
            }
        }
        return true;
    }

    /** GUI 用自定义熔炉菜单（套原版熔炉逻辑），容器与数据数组都来自本 BE。 */
    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new InfernalChefMenu(containerId, inventory, this, this.dataAccess);
    }
}
