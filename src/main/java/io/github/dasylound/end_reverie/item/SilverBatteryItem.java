package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.DragonBreathSilverConverterBlockEntity;
import io.github.dasylound.end_reverie.accessor.AbstractFurnaceAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.Consumer;

/**
 * 银质电池：可储存银质能量（1 点 = 银发电机供能 1 tick，20 tick = 1 秒）。
 * 容量由具体铸材决定：
 * <ul>
 *   <li>石像鬼之核制银质电池（{@code silver_battery}）：{@link #CAPACITY_60S} 点 = 60 秒供能；</li>
 *   <li>吸血鬼之心制银质电池（{@code vampire_heart_silver_battery}）：{@link #CAPACITY_30S} 点 = 30 秒供能；</li>
 *   <li>末影之眼制银质电池（{@code ender_eye_silver_battery}）：{@link #CAPACITY_45S} 点 = 45 秒供能。</li>
 * </ul>
 * 充电方式（手持电池右键对应方块，Shift+右键则照常打开方块界面）：
 * <ul>
 *   <li>龙息银质信号源转换器：抽取机内已积蓄的银质能量；</li>
 *   <li>高炉：抽走炉内正在燃烧的剩余燃料时间，按「燃烧 tick × 1.5」折算为银质能量
 *       （与银发电机读高炉燃料的换算一致），被抽走的燃料时间相应缩短。</li>
 * </ul>
 * 充好电的电池放进银发电机 GUI 的 9 个电池槽位，发电机没有贴着高炉 / 转换器时
 * 会按 1 点/tick 自动耗用电池供能。
 */
public class SilverBatteryItem extends Item {

    public static final String TAG_ENERGY = "end_reverie_silver_energy";
    /** 30 秒供能对应的容量（1 点 = 1 tick，20 tick = 1 秒）。 */
    public static final int CAPACITY_30S = 600;
    /** 45 秒供能对应的容量。 */
    public static final int CAPACITY_45S = 900;
    /** 60 秒供能对应的容量。 */
    public static final int CAPACITY_60S = 1200;

    /** 本电池的容量（银质能量点数）：由具体物品决定（石像鬼之核 1200 点 / 60 秒，吸血鬼之心 600 点 / 30 秒）。 */
    private final int capacity;

    public SilverBatteryItem(Properties properties, int capacity) {
        super(properties);
        this.capacity = capacity;
    }

    /** 是否为银质电池（供发电机槽位过滤用）。 */
    public static boolean isBattery(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof SilverBatteryItem;
    }

    /** 读取电池容量（非电池返回 0）。 */
    public static int getCapacity(ItemStack stack) {
        return stack.getItem() instanceof SilverBatteryItem battery ? battery.capacity : 0;
    }

    /** 读取电池当前储存的银质能量（0~本电池容量）。 */
    public static int getEnergy(ItemStack stack) {
        int cap = getCapacity(stack);
        if (cap <= 0) return 0;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return Math.max(0, Math.min(cap, tag.getIntOr(TAG_ENERGY, 0)));
    }

    /** 写入电池储存的银质能量（自动收敛到 0~本电池容量）。 */
    public static void setEnergy(ItemStack stack, int energy) {
        int cap = getCapacity(stack);
        if (cap <= 0) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack,
            tag -> tag.putInt(TAG_ENERGY, Math.max(0, Math.min(cap, energy))));
    }

    // ==================== 充电助手（方块侧拦截用） ====================
    // 方块的 useItemOn 会先于物品 useOn 消费右键（打开界面），因此手持电池充电
    // 由转换器方块与高炉 Mixin 在方块侧调用这些助手完成。

    /**
     * 手持电池且非潜行、电量未满：这次右键应被视为「充电动作」。
     * 客户端据此消费右键、不打开方块界面；服务端若实际没充到能量，仍会另行打开界面。
     */
    public static boolean wantsCharge(Player player, ItemStack stack) {
        return player != null && !player.isShiftKeyDown()
            && isBattery(stack) && getEnergy(stack) < getCapacity(stack);
    }

    /** 从龙息银质信号源转换器给电池充电，返回实际充入的点数（0 = 没充到）。 */
    public static int chargeFromConverter(ItemStack stack, DragonBreathSilverConverterBlockEntity converter) {
        int free = getCapacity(stack) - getEnergy(stack);
        if (free <= 0) return 0;
        int gained = converter.extractSilverEnergy(free);
        if (gained > 0) setEnergy(stack, getEnergy(stack) + gained);
        return gained;
    }

    /** 从正在燃烧的高炉抽走剩余燃料时间给电池充电（燃烧 tick × 1.5 折算），返回实际充入点数。 */
    public static int chargeFromFurnace(ItemStack stack, AbstractFurnaceBlockEntity furnace) {
        int free = getCapacity(stack) - getEnergy(stack);
        if (free <= 0) return 0;
        AbstractFurnaceAccessor accessor = (AbstractFurnaceAccessor) furnace;
        int lit = accessor.endReverie$getLitTimeRemaining();
        if (lit <= 0) return 0;
        // 需要抽走的燃烧 tick = ⌈free / 1.5⌉；换算回银质能量时截断到剩余容量
        int take = Math.min(lit, (free * 2 + 2) / 3);
        int gained = Math.min(free, take * 3 / 2);
        accessor.endReverie$setLitTimeRemaining(lit - take);
        if (gained > 0) setEnergy(stack, getEnergy(stack) + gained);
        return gained;
    }

    /** 充电成功音效。 */
    public static void playChargeSound(Level level, BlockPos pos) {
        level.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.7F, 1.3F);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockEntity be = level.getBlockEntity(pos);
        boolean isConverter = be instanceof DragonBreathSilverConverterBlockEntity;
        boolean isFurnace = be instanceof AbstractFurnaceBlockEntity
            && level.getBlockState(pos).getBlock() == Blocks.BLAST_FURNACE;
        if (!isConverter && !isFurnace) return InteractionResult.PASS;
        // Shift+右键：不充电，交给原版交互（打开高炉 / 转换器界面）
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        ItemStack stack = context.getItemInHand();
        int gained = isConverter
            ? chargeFromConverter(stack, (DragonBreathSilverConverterBlockEntity) be)
            : chargeFromFurnace(stack, (AbstractFurnaceBlockEntity) be);
        if (gained <= 0) return InteractionResult.PASS;
        playChargeSound(level, pos);
        return InteractionResult.SUCCESS;
    }

    /** 电量条：有电时显示，宽度随电量比例。 */
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getEnergy(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int cap = getCapacity(stack);
        return cap <= 0 ? 0 : Math.round(13.0F * getEnergy(stack) / (float) cap);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFF54C8DF;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        int cap = getCapacity(stack);
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.1", cap, cap / 20)
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.2")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.3")
            .withStyle(ChatFormatting.GRAY));
        int energy = getEnergy(stack);
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.stored", energy, cap)
            .withStyle(ChatFormatting.AQUA));
    }
}
