package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.SilverBatteryItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.FuelValues;

/**
 * 银发电机的方块实体：读取贴着的燃料来源或机内电池，按时长输出红石模拟信号。
 *
 * 三种燃料来源（按优先级）：
 * 1) 橙红面（FACING）正对高炉：读高炉燃料槽（槽位 1），总时长 = 该燃料原版燃烧 tick × 1.5
 *    （煤 1600×1.5=2400 tick=2 分钟）；信号强度 = 剩余 tick / 总 tick × 15。
 * 2) 橙红面正对「龙息银质信号源转换器」：以 1 点银质能量 = 1 tick 供能的速率持续抽取，
 *    机内保留最多 {@link #SILVER_ENERGY_DRAW} tick 的缓冲。只要转换器还有银质能量
 *    （无论是存的、投瓶补的，还是被龙息覆盖时每 tick 缓慢充的），缓冲会立刻补满并
 *    持续输出满强度 15 的红石信号，不会因分批抽取而出现信号断续；转换器耗尽后缓冲
 *    再平滑递减到 0。
 * 3) 机内电池槽位（GUI 里 9 格，只收银质电池）：前两者都不在场时，每 tick 从电池
 *    抽取 1 点银质能量供能；信号强度 = 电池剩余总能量 / 单节电池满容量 × 15（多节
 *    同时供电时可长时间保持满强度）。
 *
 * 高炉模式下中途取出燃料，本次倒计时照常走完（不因燃料消失清零）；
 * 燃料种类变化，或倒计时归零后燃料槽仍有燃料（补煤 / 高炉持续燃烧）时重新计时。
 */
public class SilverGeneratorBlockEntity extends BlockEntity implements MenuProvider, Container {
    private static final int FUEL_SLOT = 1;                 // AbstractFurnaceBlockEntity.SLOT_FUEL
    private static final String NBT_REMAINING = "remaining";
    private static final String NBT_TOTAL = "total";
    private static final String NBT_LAST_FUEL = "lastFuel";
    private static final String NBT_SILVER_BUFFER = "SilverBuffer";
    private static final String NBT_BATTERIES = "Batteries";
    /** 银质能量缓冲上限（tick），与煤在发电机里的时长一致；1 点银质能量 = 1 tick 供能。 */
    private static final int SILVER_ENERGY_DRAW = 2400;
    /** 银质能量燃料的内部标识，用于与高炉燃料区分开、切回高炉时能重新计时。 */
    private static final String SILVER_ENERGY_FUEL_ID = "end_reverie:silver_energy";
    /** 银质电池的内部燃料标识。 */
    private static final String SILVER_BATTERY_FUEL_ID = "end_reverie:silver_battery";

    /** 机内电池槽位数：GUI 里一排 9 格。 */
    public static final int BATTERY_SLOTS = 9;

    private int remainingTicks = 0;   // 高炉模式：剩余 tick
    private int totalTicks = 0;       // 高炉模式：本次总时长 tick
    private int silverBuffer = 0;     // 转换器模式：已抽入的银质能量缓冲（tick）
    private String lastFuelId = "";   // 上次触发计时的燃料注册名（空=无）
    private int lastSignal = -1;      // 上次对外输出的强度，用于只在变化时通知比较器

    /** 机内电池槽位：只放银质电池。 */
    private final ItemStack[] batteries = new ItemStack[BATTERY_SLOTS];

    /** 给 GUI 同步的数据：0 = 当前供能源能量，1 = 当前供能源容量上限，2 = 供能源模式 */
    public final ContainerData dataAccess = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> currentEnergy();
                case 1 -> currentMax();
                case 2 -> currentMode();
                default -> 0;
            };
        }
        @Override public void set(int index, int value) { }
        @Override public int getCount() {
            return 3;
        }
    };

    /** 供能源模式：0 = 未供能，1 = 高炉燃料，2 = 龙息转换器，3 = 机内电池。 */
    public static final int MODE_IDLE = 0;
    public static final int MODE_FURNACE = 1;
    public static final int MODE_CONVERTER = 2;
    public static final int MODE_BATTERY = 3;

    /** 当前供能源模式（按 lastFuelId 判定，与 tick 的分支保持一致）。 */
    public int currentMode() {
        if (SILVER_ENERGY_FUEL_ID.equals(lastFuelId)) return MODE_CONVERTER;
        if (SILVER_BATTERY_FUEL_ID.equals(lastFuelId)) return MODE_BATTERY;
        if (!lastFuelId.isEmpty()) return MODE_FURNACE;
        return MODE_IDLE;
    }

    /** 当前供能源剩余能量：转换器=机内缓冲，电池=电池总能量，高炉=剩余燃烧 tick。 */
    public int currentEnergy() {
        return switch (currentMode()) {
            case MODE_CONVERTER -> silverBuffer;
            case MODE_BATTERY -> totalBatteryEnergy();
            case MODE_FURNACE -> Math.max(0, remainingTicks);
            default -> 0;
        };
    }

    /** 当前供能源容量上限：转换器=缓冲上限，电池=机内各电池容量之和，高炉=本次总时长。 */
    public int currentMax() {
        return switch (currentMode()) {
            case MODE_CONVERTER -> SILVER_ENERGY_DRAW;
            case MODE_BATTERY -> {
                int cap = totalBatteryCapacity();
                yield cap > 0 ? cap : BATTERY_SLOTS * SilverBatteryItem.CAPACITY_60S;
            }
            case MODE_FURNACE -> Math.max(0, totalTicks);
            default -> 0;
        };
    }

    public SilverGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.SILVER_GENERATOR_BE_TYPE.get(), pos, state);
        for (int i = 0; i < BATTERY_SLOTS; i++) batteries[i] = ItemStack.EMPTY;
    }

    /** 机内电池当前储存的银质能量总和。 */
    public int totalBatteryEnergy() {
        int sum = 0;
        for (ItemStack stack : batteries) {
            if (SilverBatteryItem.isBattery(stack)) sum += SilverBatteryItem.getEnergy(stack);
        }
        return sum;
    }

    /** 机内各电池的容量总和（兼容不同铸材的电池混装）。 */
    public int totalBatteryCapacity() {
        int sum = 0;
        for (ItemStack stack : batteries) {
            if (SilverBatteryItem.isBattery(stack)) sum += SilverBatteryItem.getCapacity(stack);
        }
        return sum;
    }

    /** 给方块读比较器信号用：0~15 */
    public int getSignalStrength() {
        if (SILVER_ENERGY_FUEL_ID.equals(lastFuelId)) {
            if (silverBuffer <= 0) return 0;
            // 缓冲接近满时保持满信号 15，耗尽时线性降到 0
            return Math.min(15, (silverBuffer * 15 + SILVER_ENERGY_DRAW - 1) / SILVER_ENERGY_DRAW);
        }
        if (SILVER_BATTERY_FUEL_ID.equals(lastFuelId)) {
            int energy = totalBatteryEnergy();
            if (energy <= 0) return 0;
            // 以机内电池总容量为满信号基准（全部满电即 15），耗尽时线性降到 0
            int cap = totalBatteryCapacity();
            if (cap <= 0) cap = SilverBatteryItem.CAPACITY_60S;
            return Math.min(15, (energy * 15 + cap - 1) / cap);
        }
        if (totalTicks <= 0 || remainingTicks <= 0) return 0;
        return remainingTicks * 15 / totalTicks;
    }

    /** 每 tick 驱动（服务端），由方块的 getTicker 挂载 */
    public static void tick(Level level, BlockPos pos, BlockState state, SilverGeneratorBlockEntity be) {
        if (level.isClientSide()) return;

        // 1. 找到 FACING 正对的方块
        Direction facing = state.getValue(SilverGeneratorBlock.FACING);
        BlockPos targetPos = pos.relative(facing);
        BlockEntity target = level.getBlockEntity(targetPos);
        boolean isBlastFurnace = level.getBlockState(targetPos).getBlock() == Blocks.BLAST_FURNACE;

        if (isBlastFurnace && target instanceof AbstractFurnaceBlockEntity furnace) {
            // 模式一：高炉燃料——读燃料槽里的燃料物品，按原版燃烧时长 ×1.5 计时
            ItemStack fuel = furnace.getItem(FUEL_SLOT);
            FuelValues fuelValues = level.fuelValues();
            String currentFuelId = getFuelId(fuel, fuelValues);
            boolean hasFuel = !currentFuelId.isEmpty();
            boolean fuelChanged = hasFuel && !currentFuelId.equals(be.lastFuelId);
            // 倒计时已归零（含从未计时）但燃料槽仍有燃料 → 重新计时。
            // 覆盖「取出燃料后倒计时走完又补上同种燃料」「首次放入燃料」等场景。
            boolean restartAfterSpent = hasFuel && be.remainingTicks <= 0;

            if (fuelChanged || restartAfterSpent) {
                int burnTicks = fuelValues.burnDuration(fuel);
                be.totalTicks = (int) Math.round(burnTicks * 1.5);
                be.remainingTicks = be.totalTicks;
                be.lastFuelId = currentFuelId;
                be.silverBuffer = 0;
                be.setChanged();
            }
        } else if (target instanceof DragonBreathSilverConverterBlockEntity converter) {
            // 模式二：龙息银质信号源转换器——持续按 1 点/tick 抽取并供能
            if (!SILVER_ENERGY_FUEL_ID.equals(be.lastFuelId)) {
                be.lastFuelId = SILVER_ENERGY_FUEL_ID;
                be.remainingTicks = 0;
                be.totalTicks = 0;
                be.silverBuffer = 0;
                be.setChanged();
            }
            // 缓冲空出多少就补多少：首次贴上去一次性充满 2400 tick，之后每 tick 补 1 点
            // （转换器若同时被龙息覆盖或补投龙息瓶，就能一直维持满缓冲与满信号）。
            int free = SILVER_ENERGY_DRAW - be.silverBuffer;
            if (free > 0 && converter.getSilverEnergy() > 0) {
                int drawn = converter.extractSilverEnergy(free);
                if (drawn > 0) {
                    be.silverBuffer += drawn;
                    be.setChanged();
                }
            }
            if (be.silverBuffer > 0) {
                be.silverBuffer--;
                be.setChanged();
            }
        } else if (be.totalBatteryEnergy() > 0) {
            // 模式三：机内银质电池——高炉 / 转换器都不在场时，每 tick 耗 1 点电池能量
            if (!SILVER_BATTERY_FUEL_ID.equals(be.lastFuelId)) {
                be.lastFuelId = SILVER_BATTERY_FUEL_ID;
                be.remainingTicks = 0;
                be.totalTicks = 0;
                be.silverBuffer = 0;
            }
            // 从第一节还有电的电池里抽 1 点银质能量
            for (ItemStack stack : be.batteries) {
                int energy = SilverBatteryItem.getEnergy(stack);
                if (energy > 0) {
                    SilverBatteryItem.setEnergy(stack, energy - 1);
                    break;
                }
            }
            be.setChanged();
        } else if (be.remainingTicks > 0) {
            // 高炉被拆/移走：本次倒计时照常走完
            be.remainingTicks--;
            be.setChanged();
        } else if (be.silverBuffer > 0) {
            // 转换器被拆/移走：已抽入的缓冲照常放完
            be.silverBuffer--;
            be.setChanged();
        }

        // 强度跨过整数边界时才通知周围（比较器据此刷新读数），避免每 tick 刷新
        int signal = be.getSignalStrength();
        if (signal != be.lastSignal) {
            be.lastSignal = signal;
            level.updateNeighborsAt(pos, state.getBlock());
        }

        // 供能中（输出信号 > 0）时点亮方块：LIT 状态带来发光与点亮贴图
        boolean active = signal > 0;
        if (state.getValue(SilverGeneratorBlock.LIT) != active) {
            level.setBlock(pos, state.setValue(SilverGeneratorBlock.LIT, active), Block.UPDATE_CLIENTS);
        }
    }

    /** 燃料的标识：只有可燃烧物才返回注册名，否则空串 */
    private static String getFuelId(ItemStack stack, FuelValues fuelValues) {
        if (stack.isEmpty() || !fuelValues.isFuel(stack)) return "";
        Item item = stack.getItem();
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? "" : id.toString();
    }

    // ==================== GUI（MenuProvider）====================

    @Override
    public net.minecraft.network.chat.Component getDisplayName() {
        return net.minecraft.network.chat.Component.translatable("container.end_reverie.silver_generator");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new SilverGeneratorMenu(containerId, inventory, this, dataAccess);
    }

    // ==================== 电池槽位（Container）====================

    @Override public int getContainerSize() { return BATTERY_SLOTS; }

    @Override public boolean isEmpty() {
        for (ItemStack s : batteries) if (!s.isEmpty()) return false;
        return true;
    }

    @Override public ItemStack getItem(int slot) {
        return slot >= 0 && slot < BATTERY_SLOTS ? batteries[slot] : ItemStack.EMPTY;
    }

    @Override public ItemStack removeItem(int slot, int count) {
        if (slot < 0 || slot >= BATTERY_SLOTS) return ItemStack.EMPTY;
        ItemStack s = batteries[slot];
        if (s.isEmpty()) return ItemStack.EMPTY;
        int n = Math.min(count, s.getCount());
        ItemStack out = s.split(n);
        if (s.isEmpty()) batteries[slot] = ItemStack.EMPTY;
        setChanged();
        return out;
    }

    @Override public ItemStack removeItemNoUpdate(int slot) {
        if (slot < 0 || slot >= BATTERY_SLOTS) return ItemStack.EMPTY;
        ItemStack s = batteries[slot];
        batteries[slot] = ItemStack.EMPTY;
        return s;
    }

    @Override public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= BATTERY_SLOTS) return;
        batteries[slot] = stack;
        setChanged();
    }

    @Override public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override public void clearContent() {
        for (int i = 0; i < BATTERY_SLOTS; i++) batteries[i] = ItemStack.EMPTY;
        setChanged();
    }

    // ==================== 存档 ====================

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt(NBT_REMAINING, remainingTicks);
        output.putInt(NBT_TOTAL, totalTicks);
        output.putInt(NBT_SILVER_BUFFER, silverBuffer);
        output.putString(NBT_LAST_FUEL, lastFuelId);
        var list = output.childrenList(NBT_BATTERIES);
        for (int i = 0; i < BATTERY_SLOTS; i++) {
            if (!batteries[i].isEmpty()) {
                var child = list.addChild();
                child.putInt("Slot", i);
                child.store("item", ItemStack.CODEC, batteries[i]);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.remainingTicks = input.getIntOr(NBT_REMAINING, 0);
        this.totalTicks = input.getIntOr(NBT_TOTAL, 0);
        this.silverBuffer = input.getIntOr(NBT_SILVER_BUFFER, 0);
        this.lastFuelId = input.getStringOr(NBT_LAST_FUEL, "");
        for (int i = 0; i < BATTERY_SLOTS; i++) batteries[i] = ItemStack.EMPTY;
        for (ValueInput child : input.childrenListOrEmpty(NBT_BATTERIES)) {
            int slot = child.getIntOr("Slot", -1);
            if (slot >= 0 && slot < BATTERY_SLOTS) {
                batteries[slot] = child.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            }
        }
    }
}
