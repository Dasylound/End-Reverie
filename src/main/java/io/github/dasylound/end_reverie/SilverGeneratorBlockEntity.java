package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.FuelValues;

import java.util.Optional;

/**
 * 银发电机的方块实体：读取贴着的高炉燃料槽，按燃料燃烧时长输出递减的红石模拟信号。
 *
 * 规则（用户确认）：
 * - 橙红面（FACING）正对高炉才工作，读高炉燃料槽（槽位 1）。
 * - 燃料放入即开始倒计时：总时长 = 该燃料原版燃烧 tick × 1.5（煤 1600×1.5=2400 tick=2 分钟）。
 * - 信号强度 = 剩余 tick / 总 tick × 15（线性递减，向下取整）。
 * - 倒计时到 0 后保持 0；中途把燃料取出，本次倒计时照常走完（不因燃料消失清零）。
 * - 燃料种类变化，或倒计时归零后燃料槽仍有燃料（补煤 / 高炉持续燃烧）时重新计时；
 *   仅同种燃料被消耗导致的数量变化不重触发。
 */
public class SilverGeneratorBlockEntity extends BlockEntity {
    private static final int FUEL_SLOT = 1;                 // AbstractFurnaceBlockEntity.SLOT_FUEL
    private static final String NBT_REMAINING = "remaining";
    private static final String NBT_TOTAL = "total";
    private static final String NBT_LAST_FUEL = "lastFuel";

    private int remainingTicks = 0;   // 剩余 tick
    private int totalTicks = 0;       // 本次总时长 tick
    private String lastFuelId = "";   // 上次触发计时的燃料注册名（空=无）
    private int lastSignal = -1;      // 上次对外输出的强度，用于只在变化时通知比较器

    public SilverGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.SILVER_GENERATOR_BE_TYPE.get(), pos, state);
    }

    /** 给方块读比较器信号用：0~15 */
    public int getSignalStrength() {
        if (totalTicks <= 0 || remainingTicks <= 0) return 0;
        return remainingTicks * 15 / totalTicks;
    }

    /** 每 tick 驱动（服务端），由方块的 getTicker 挂载 */
    public static void tick(Level level, BlockPos pos, BlockState state, SilverGeneratorBlockEntity be) {
        if (level.isClientSide()) return;

        // 1. 找到 FACING 正对的高炉方块实体
        Direction facing = state.getValue(SilverGeneratorBlock.FACING);
        BlockPos furnacePos = pos.relative(facing);
        BlockEntity target = level.getBlockEntity(furnacePos);
        boolean isBlastFurnace = level.getBlockState(furnacePos).getBlock() == Blocks.BLAST_FURNACE;

        // 2. 读燃料槽里的燃料物品（若不是高炉则视为无燃料）
        ItemStack fuel = ItemStack.EMPTY;
        if (isBlastFurnace && target instanceof AbstractFurnaceBlockEntity furnace) {
            fuel = furnace.getItem(FUEL_SLOT);
        }

        FuelValues fuelValues = level.fuelValues();
        String currentFuelId = getFuelId(fuel, fuelValues);
        boolean hasFuel = !currentFuelId.isEmpty();
        boolean fuelChanged = hasFuel && !currentFuelId.equals(be.lastFuelId);
        // 倒计时已归零（含从未计时）但燃料槽仍有燃料 → 重新计时。
        // 覆盖「取出燃料后倒计时走完又补上同种燃料」「首次放入燃料」等场景。
        boolean restartAfterSpent = hasFuel && be.remainingTicks <= 0;

        // 3. 换上新燃料 / 倒计时结束后仍有燃料 → 重新计时
        if (fuelChanged || restartAfterSpent) {
            int burnTicks = fuelValues.burnDuration(fuel);
            be.totalTicks = (int) Math.round(burnTicks * 1.5);
            be.remainingTicks = be.totalTicks;
            be.lastFuelId = currentFuelId;
        }

        // 4. 倒计时递减（取出燃料也照常走完本次）
        if (be.remainingTicks > 0) {
            be.remainingTicks--;
            be.setChanged();
        }

        // 5. 强度跨过整数边界时才通知周围（比较器据此刷新读数），避免每 tick 刷新
        int signal = be.getSignalStrength();
        if (signal != be.lastSignal) {
            be.lastSignal = signal;
            level.updateNeighborsAt(pos, state.getBlock());
        }
    }

    /** 燃料的标识：只有可燃烧物才返回注册名，否则空串 */
    private static String getFuelId(ItemStack stack, FuelValues fuelValues) {
        if (stack.isEmpty() || !fuelValues.isFuel(stack)) return "";
        Item item = stack.getItem();
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? "" : id.toString();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt(NBT_REMAINING, remainingTicks);
        output.putInt(NBT_TOTAL, totalTicks);
        output.putString(NBT_LAST_FUEL, lastFuelId);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.remainingTicks = input.getIntOr(NBT_REMAINING, 0);
        this.totalTicks = input.getIntOr(NBT_TOTAL, 0);
        this.lastFuelId = input.getStringOr(NBT_LAST_FUEL, "");
    }
}
