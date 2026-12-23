package io.github.dasylound.end_reverie.terminal;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;

import java.util.List;
import java.util.Optional;

/**
 * 新末终端菜单：5×5 合成网格，使用自定义配方类型 end_reverie:reverie_terminal。
 * 继承原版 AbstractCraftingMenu(5,5)，只是把配方查找换成自定义 RecipeType。
 */
public class ReverieTerminalMenu extends AbstractCraftingMenu {
    private static final int RESULT_SLOT = 0;
    private static final int GRID_START = 1;
    private static final int GRID_END = GRID_START + ReverieTerminalBlockEntity.SIZE; // 26
    private static final int INV_START = GRID_END;

    private final ContainerLevelAccess access;
    private final Player player;
    private boolean suppressRecheck;

    // 客户端构造
    public ReverieTerminalMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, ContainerLevelAccess.NULL);
    }

    // 服务端构造（通过方块位置）
    public ReverieTerminalMenu(int containerId, Inventory inventory, BlockPos pos) {
        this(containerId, inventory, ContainerLevelAccess.create(inventory.player.level(), pos));
    }

    public ReverieTerminalMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
        super(EndReverieTerminalRegisters.REVERIE_TERMINAL_MENU.get(), containerId,
              ReverieTerminalBlockEntity.GRID, ReverieTerminalBlockEntity.GRID);
        this.access = access;
        this.player = inventory.player;

        // 输出槽（所有格子再右/下移 1px）
        this.addResultSlot(player, 145, 60);
        // 5×5 网格（所有格子再右/下移 1px）
        this.addCraftingGridSlots(27, 32);
        // 玩家背包：所有格子再右/下移 1px
        int invX = 8;
        int invY = 134;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + (row + 1) * 9, invX + col * 18, invY + row * 18));
            }
        }
        // 快捷栏按你修正后的贴图再下移 4px（标准 +58 → +62）
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, invX + col * 18, invY + 62));
        }
    }

    /** 查配方：终端专用配方优先，其次原版工作台配方（终端是上位，2×2/3×3 都能做）。 */
    private Optional<RecipeHolder<? extends CraftingRecipe>> findRecipe(CraftingInput input, ServerLevel level) {
        RecipeManager manager = level.getServer().getRecipeManager();
        Optional<RecipeHolder<ReverieTerminalRecipe>> terminal = manager.getRecipeFor(
            EndReverieTerminalRegisters.REVERIE_TERMINAL_RECIPE_TYPE.get(), input, level);
        if (terminal.isPresent()) {
            return Optional.of((RecipeHolder<? extends CraftingRecipe>) terminal.get());
        }
        return manager.getRecipeFor(RecipeType.CRAFTING, input, level)
            .map(holder -> (RecipeHolder<? extends CraftingRecipe>) holder);
    }

    /** 重新计算输出槽（照抄原版 CraftingMenu.slotChangedCraftingGrid，支持终端 + 原版工作台配方）。 */
    private void slotChangedCraftingGrid() {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        Level level = player.level();
        if (!(level instanceof ServerLevel serverLevel)) return;

        ItemStack result = ItemStack.EMPTY;
        CraftingInput input = craftSlots.asCraftInput();
        Optional<RecipeHolder<? extends CraftingRecipe>> found = findRecipe(input, serverLevel);

        if (found.isPresent()) {
            RecipeHolder<? extends CraftingRecipe> holder = found.get();
            if (resultSlots.setRecipeUsed(serverPlayer, holder)) {
                result = holder.value().assemble(input, serverLevel.registryAccess());
            }
        }
        resultSlots.setItem(0, result);
        serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(
            containerId, getStateId(), 0, result));
    }

    /** 输出槽：按配方 counts 先多扣 (count-1)，再由原版 ResultSlot 扣最后 1 个并处理容器/成就。 */
    @Override
    protected Slot addResultSlot(Player player, int x, int y) {
        return this.addSlot(new ResultSlot(player, this.craftSlots, this.resultSlots, 0, x, y) {
            @Override
            public void onTake(Player player, ItemStack stack) {
                CraftingContainer grid = (CraftingContainer) this.container;
                if (player.level() instanceof ServerLevel serverLevel) {
                    CraftingInput input = grid.asCraftInput();
                    Optional<RecipeHolder<ReverieTerminalRecipe>> found = serverLevel.getServer()
                        .getRecipeManager().getRecipeFor(
                            EndReverieTerminalRegisters.REVERIE_TERMINAL_RECIPE_TYPE.get(), input, serverLevel);
                    if (found.isPresent()) {
                        ReverieTerminalRecipe recipe = found.get().value();
                        int minX = ReverieTerminalBlockEntity.GRID, maxX = -1;
                        int minY = ReverieTerminalBlockEntity.GRID, maxY = -1;
                        for (int i = 0; i < grid.getContainerSize(); i++) {
                            if (!grid.getItem(i).isEmpty()) {
                                int gx = i % ReverieTerminalBlockEntity.GRID;
                                int gy = i / ReverieTerminalBlockEntity.GRID;
                                minX = Math.min(minX, gx);
                                maxX = Math.max(maxX, gx);
                                minY = Math.min(minY, gy);
                                maxY = Math.max(maxY, gy);
                            }
                        }
                        if (maxX >= 0) {
                            for (int i = 0; i < grid.getContainerSize(); i++) {
                                if (grid.getItem(i).isEmpty()) continue;
                                int gx = i % ReverieTerminalBlockEntity.GRID - minX;
                                int gy = i / ReverieTerminalBlockEntity.GRID - minY;
                                int extra = recipe.requiredCount(gx, gy) - 1;
                                if (extra > 0) grid.removeItem(i, extra);
                            }
                        }
                    }
                }
                super.onTake(player, stack);
            }
        });
    }

    @Override
    public void slotsChanged(Container container) {
        if (!suppressRecheck) access.execute((level, pos) -> {
            if (level instanceof ServerLevel serverLevel) slotChangedCraftingGrid();
        });
    }

    @Override
    public void beginPlacingRecipe() {
        this.suppressRecheck = true;
    }

    @Override
    public void finishPlacingRecipe(ServerLevel level, RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe> recipe) {
        this.suppressRecheck = false;
        slotChangedCraftingGrid();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> this.clearContainer(player, craftSlots));
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, io.github.dasylound.end_reverie.EndReverie.REVERIE_TERMINAL_BLOCK.get());
    }

    @Override
    public Slot getResultSlot() {
        return slots.get(RESULT_SLOT);
    }

    @Override
    public List<Slot> getInputGridSlots() {
        return slots.subList(GRID_START, GRID_END);
    }

    @Override
    protected Player owner() {
        return player;
    }

    @Override
    public net.minecraft.world.inventory.RecipeBookType getRecipeBookType() {
        return net.minecraft.world.inventory.RecipeBookType.CRAFTING;
    }

    /** Shift 取物：输出槽优先塞进背包，网格与背包之间互相转移。 */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index == RESULT_SLOT) {
                if (!moveItemStackTo(stack, INV_START, INV_START + 36, true)) return ItemStack.EMPTY;
                slot.onQuickCraft(stack, result);
            } else if (index >= INV_START) {
                if (!moveItemStackTo(stack, GRID_START, GRID_END, false)
                    && !moveItemStackTo(stack, INV_START, INV_START + 9, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, INV_START, INV_START + 36, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == result.getCount()) return ItemStack.EMPTY;
            slot.onTake(player, stack);
        }
        return result;
    }
}
