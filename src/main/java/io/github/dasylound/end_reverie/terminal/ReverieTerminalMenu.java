package io.github.dasylound.end_reverie.terminal;

import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Optional;

/**
 * 新末终端菜单：5×5 合成网格 + 红石块动力槽。
 * 只有动力槽放入红石块时才能合成；终端专用配方优先，其次原版工作台配方。
 */
public class ReverieTerminalMenu extends AbstractCraftingMenu {
    private static final int RESULT_SLOT = 0;
    private static final int GRID_START = 1;
    private static final int GRID_END = GRID_START + ReverieTerminalBlockEntity.SIZE; // 26
    private static final int POWER_SLOT = GRID_END;                                   // 26
    private static final int INV_START = GRID_END + 1;                                // 27

    /** 彩蛋「葬枯枝爪」：13 根摧枯朽木摆成三叉戟，不注册进配方表，任何配方书/查看器都查不到。 */
    private static final String[] SECRET_CLAW_PATTERN = {
        "D.D.D",
        "D.D.D",
        "DDDDD",
        "..D..",
        "..D.."
    };

    private final ContainerLevelAccess access;
    private final Player player;
    private final ReverieTerminalBlockEntity blockEntity;
    private final SimpleContainer powerContainer = new SimpleContainer(1);
    private final DataSlot powerState = DataSlot.standalone();
    private boolean suppressRecheck;

    // 客户端构造
    public ReverieTerminalMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, ContainerLevelAccess.NULL, null);
    }

    // 服务端构造（通过方块位置）
    public ReverieTerminalMenu(int containerId, Inventory inventory, BlockPos pos) {
        this(containerId, inventory,
            ContainerLevelAccess.create(inventory.player.level(), pos),
            inventory.player.level().getBlockEntity(pos) instanceof ReverieTerminalBlockEntity be ? be : null);
    }

    public ReverieTerminalMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
        this(containerId, inventory, access, null);
    }

    private ReverieTerminalMenu(int containerId, Inventory inventory, ContainerLevelAccess access,
                                ReverieTerminalBlockEntity blockEntity) {
        super(EndReverieTerminalRegisters.REVERIE_TERMINAL_MENU.get(), containerId,
              ReverieTerminalBlockEntity.GRID, ReverieTerminalBlockEntity.GRID);
        this.access = access;
        this.player = inventory.player;
        this.blockEntity = blockEntity;
        if (blockEntity != null) {
            this.powerContainer.setItem(0, blockEntity.getPowerItem().copy());
        }
        this.powerState.set(isPowered() ? 1 : 0);
        this.addDataSlot(this.powerState);
        if (blockEntity != null && player instanceof ServerPlayer serverPlayer && !isPowered()) {
            serverPlayer.displayClientMessage(
                Component.translatable("message.end_reverie.reverie_terminal_no_power"), true);
        }

        // 输出槽：箭头右侧的大槽（内容区 169..192 × 50..73，16×16 物品居中）
        this.addResultSlot(player, 173, 54);
        // 5×5 网格：贴图边框左上角 (42,17)，槽位内容左上角 +1
        this.addCraftingGridSlots(43, 18);
        // 动力槽：贴图边框左上角 (135,109)，只接受红石块
        this.addSlot(new Slot(powerContainer, 0, 136, 110) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(Items.REDSTONE_BLOCK);
            }

            @Override
            public void setChanged() {
                super.setChanged();
                syncPower();
            }
        });
        // 玩家背包：贴图第一格边框左上角 (35,133)
        int invX = 36;
        int invY = 134;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + (row + 1) * 9, invX + col * 18, invY + row * 18));
            }
        }
        // 快捷栏：贴图第一格边框左上角 (35,191)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, invX + col * 18, invY + 58));
        }
    }

    /** 是否有动力（红石块）。客户端用同步的 DataSlot，服务端用实际容器。 */
    public boolean isPowered() {
        return blockEntity == null
            ? powerState.get() == 1
            : powerContainer.getItem(0).is(Items.REDSTONE_BLOCK);
    }

    /** 动力槽变化后写回方块实体、同步客户端槽位与输出。 */
    private void syncPower() {
        if (blockEntity == null) return;
        blockEntity.setPowerItem(powerContainer.getItem(0).copy());
        powerState.set(isPowered() ? 1 : 0);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(
                containerId, getStateId(), POWER_SLOT, powerContainer.getItem(0)));
        }
        slotChangedCraftingGrid();
    }

    @Override
    public void broadcastChanges() {
        if (blockEntity != null) {
            powerState.set(isPowered() ? 1 : 0);
        }
        super.broadcastChanges();
    }

    /** 彩蛋判定：5×5 网格必须精确摆出 13 根摧枯朽木的三叉戟，多一根少一根都不算。 */
    private static boolean matchesSecretClaw(CraftingContainer grid) {
        int size = ReverieTerminalBlockEntity.GRID;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean need = SECRET_CLAW_PATTERN[y].charAt(x) == 'D';
                ItemStack stack = grid.getItem(x + y * size);
                if (need != stack.is(EndReverie.DECAYED_WOOD.get())) return false;
            }
        }
        return true;
    }

    /**
     * 破损的裁世之刃修复：5×5 中心放破损刀，周围一圈任意 2 格放终焉龙晶，
     * 其余格全空且动力槽供能（红石块），产出绑定两颗龙晶的完好龙炎·终末赭霆裁世。
     */
    private static boolean matchesBladeRepair(CraftingContainer grid) {
        int size = ReverieTerminalBlockEntity.GRID;
        int cx = size / 2, cy = size / 2;
        if (!grid.getItem(cx + cy * size).is(EndReverie.BROKEN_FINAL_OCHRE_THUNDER_BLADE.get())) {
            return false;
        }
        int crystals = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                ItemStack stack = grid.getItem(x + y * size);
                if (x == cx && y == cy) continue;
                boolean ring = Math.abs(x - cx) <= 1 && Math.abs(y - cy) <= 1;
                if (ring && stack.is(EndReverie.END_DRAGON_CRYSTAL.get())) {
                    crystals++;
                } else if (!stack.isEmpty()) {
                    return false;
                }
            }
        }
        return crystals == 2;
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

    /** 重新计算输出槽（无动力时清空输出，不计算配方）。 */
    private void slotChangedCraftingGrid() {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        Level level = player.level();
        if (!(level instanceof ServerLevel serverLevel)) return;

        ItemStack result = ItemStack.EMPTY;
        if (isPowered()) {
            if (matchesSecretClaw(craftSlots)) {
                result = new ItemStack(EndReverie.WITHERED_BRANCH_CLAW.get());
            } else if (matchesBladeRepair(craftSlots)) {
                result = io.github.dasylound.end_reverie.item.FinalOchreThunderBladeItem.createFull();
            } else {
                CraftingInput input = craftSlots.asCraftInput();
                Optional<RecipeHolder<? extends CraftingRecipe>> found = findRecipe(input, serverLevel);
                if (found.isPresent()) {
                    RecipeHolder<? extends CraftingRecipe> holder = found.get();
                    if (resultSlots.setRecipeUsed(serverPlayer, holder)) {
                        result = holder.value().assemble(input, serverLevel.registryAccess());
                    }
                }
            }
        }
        resultSlots.setItem(0, result);
        serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(
            containerId, getStateId(), 0, result));
    }

    /**
     * 输出槽：无动力不可取；有动力时亲自扣除材料，避免原版 ResultSlot
     * 查不到终端专用配方而把全部输入当「剩余物品」塞回网格（导致不消耗材料）。
     */
    @Override
    protected Slot addResultSlot(Player player, int x, int y) {
        return this.addSlot(new ResultSlot(player, this.craftSlots, this.resultSlots, 0, x, y) {
            @Override
            public void onTake(Player player, ItemStack stack) {
                if (!isPowered()) {
                    player.displayClientMessage(
                        Component.translatable("message.end_reverie.reverie_terminal_no_power"), true);
                    return;
                }
                if (!(player.level() instanceof ServerLevel serverLevel)) return;
                CraftingContainer grid = ReverieTerminalMenu.this.craftSlots;
                if (matchesSecretClaw(grid)) {
                    // 彩蛋配方：精确扣掉 13 根摧枯朽木，不走配方表
                    for (int i = 0; i < grid.getContainerSize(); i++) {
                        if (!grid.getItem(i).isEmpty()) grid.removeItem(i, 1);
                    }
                    checkTakeAchievements(stack);
                    return;
                }
                if (matchesBladeRepair(grid)) {
                    int cx = ReverieTerminalBlockEntity.GRID / 2;
                    int cy = ReverieTerminalBlockEntity.GRID / 2;
                    grid.removeItem(cx + cy * ReverieTerminalBlockEntity.GRID, 1);
                    int taken = 0;
                    for (int y = 0; y < ReverieTerminalBlockEntity.GRID && taken < 2; y++) {
                        for (int x = 0; x < ReverieTerminalBlockEntity.GRID && taken < 2; x++) {
                            if (x == cx && y == cy) continue;
                            int idx = x + y * ReverieTerminalBlockEntity.GRID;
                            if (grid.getItem(idx).is(EndReverie.END_DRAGON_CRYSTAL.get())) {
                                grid.removeItem(idx, 1);
                                taken++;
                            }
                        }
                    }
                    checkTakeAchievements(stack);
                    return;
                }
                CraftingInput input = grid.asCraftInput();
                // 与产出使用同一个 findRecipe，保证「能产出就必扣料」
                Optional<RecipeHolder<? extends CraftingRecipe>> found = findRecipe(input, serverLevel);
                if (found.isEmpty()) return;

                int consumed = 0;
                RecipeHolder<? extends CraftingRecipe> holder = found.get();
                if (holder.value() instanceof ReverieTerminalRecipe recipe) {
                    int minX = ReverieTerminalBlockEntity.GRID, minY = ReverieTerminalBlockEntity.GRID;
                    for (int i = 0; i < grid.getContainerSize(); i++) {
                        if (!grid.getItem(i).isEmpty()) {
                            minX = Math.min(minX, i % ReverieTerminalBlockEntity.GRID);
                            minY = Math.min(minY, i / ReverieTerminalBlockEntity.GRID);
                        }
                    }
                    for (int i = 0; i < grid.getContainerSize(); i++) {
                        if (grid.getItem(i).isEmpty()) continue;
                        int need = recipe.requiredCount(i % ReverieTerminalBlockEntity.GRID - minX,
                                                        i / ReverieTerminalBlockEntity.GRID - minY);
                        if (need > 0) {
                            grid.removeItem(i, need);
                            consumed += need;
                        }
                    }
                } else {
                    CraftingInput.Positioned positioned = grid.asPositionedCraftInput();
                    CraftingInput cropped = positioned.input();
                    NonNullList<ItemStack> remaining = holder.value().getRemainingItems(cropped);
                    for (int ry = 0; ry < cropped.height(); ry++) {
                        for (int rx = 0; rx < cropped.width(); rx++) {
                            int idx = (rx + positioned.left()) + (ry + positioned.top()) * ReverieTerminalBlockEntity.GRID;
                            grid.removeItem(idx, 1);
                            consumed++;
                            ItemStack remnant = remaining.get(rx + ry * cropped.width());
                            if (!remnant.isEmpty()) {
                                ItemStack current = grid.getItem(idx);
                                if (current.isEmpty()) grid.setItem(idx, remnant);
                                else current.grow(remnant.getCount());
                            }
                        }
                    }
                }
                if (consumed == 0) {
                    // 兜底：按实际占用的裁剪区每格扣 1
                    CraftingInput.Positioned positioned = grid.asPositionedCraftInput();
                    CraftingInput cropped = positioned.input();
                    for (int ry = 0; ry < cropped.height(); ry++) {
                        for (int rx = 0; rx < cropped.width(); rx++) {
                            grid.removeItem((rx + positioned.left()) + (ry + positioned.top()) * ReverieTerminalBlockEntity.GRID, 1);
                        }
                    }
                }
                checkTakeAchievements(stack);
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
        // 只清 5×5 合成网格，动力槽里的红石块保留在方块实体中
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

    /** Shift 取物：输出槽优先塞进背包，网格与背包之间互相转移，动力槽只接收红石块。 */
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
            } else if (index == POWER_SLOT) {
                if (!moveItemStackTo(stack, INV_START, INV_START + 36, true)) return ItemStack.EMPTY;
            } else if (index >= INV_START) {
                if (!moveItemStackTo(stack, POWER_SLOT, POWER_SLOT + 1, false)
                    && !moveItemStackTo(stack, GRID_START, GRID_END, false)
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
