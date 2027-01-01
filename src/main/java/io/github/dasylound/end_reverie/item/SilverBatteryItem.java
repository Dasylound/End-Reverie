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
 * 石像鬼之核制银质电池：以石像鬼之核铸成的蓄能罐，可储存银质能量。
 *
 * <p>容量 {@link #CAPACITY} 点（1 点银质能量 = 银发电机供能 1 tick，即一满电池可供能
 * 30 秒）。充电方式（手持电池右键对应方块，Shift+右键则照常打开方块界面）：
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
    /** 电池容量（银质能量点数）：600 点 = 600 tick = 30 秒发电机供能。 */
    public static final int CAPACITY = 600;

    public SilverBatteryItem(Properties properties) {
        super(properties);
    }

    /** 是否为银质电池（供发电机槽位过滤用）。 */
    public static boolean isBattery(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof SilverBatteryItem;
    }

    /** 读取电池当前储存的银质能量（0~{@link #CAPACITY}）。 */
    public static int getEnergy(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return Math.max(0, Math.min(CAPACITY, tag.getIntOr(TAG_ENERGY, 0)));
    }

    /** 写入电池储存的银质能量（自动收敛到 0~{@link #CAPACITY}）。 */
    public static void setEnergy(ItemStack stack, int energy) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack,
            tag -> tag.putInt(TAG_ENERGY, Math.max(0, Math.min(CAPACITY, energy))));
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
        int free = CAPACITY - getEnergy(stack);
        int gained = 0;
        if (isConverter) {
            if (free > 0) {
                gained = ((DragonBreathSilverConverterBlockEntity) be).extractSilverEnergy(free);
            }
        } else {
            AbstractFurnaceAccessor furnace = (AbstractFurnaceAccessor) be;
            int lit = furnace.endReverie$getLitTimeRemaining();
            if (lit > 0 && free > 0) {
                // 需要抽走的燃烧 tick = ⌈free / 1.5⌉；换算回银质能量时截断到剩余容量
                int take = Math.min(lit, (free * 2 + 2) / 3);
                gained = Math.min(free, take * 3 / 2);
                furnace.endReverie$setLitTimeRemaining(lit - take);
            }
        }
        if (gained <= 0) return InteractionResult.PASS;
        setEnergy(stack, getEnergy(stack) + gained);
        level.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
            SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.7F, 1.3F);
        return InteractionResult.SUCCESS;
    }

    /** 电量条：有电时显示，宽度随电量比例。 */
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getEnergy(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * getEnergy(stack) / (float) CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFF54C8DF;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.1")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.2")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.3")
            .withStyle(ChatFormatting.GRAY));
        int energy = getEnergy(stack);
        tooltip.accept(Component.translatable("tooltip.end_reverie.silver_battery.stored", energy, CAPACITY)
            .withStyle(ChatFormatting.AQUA));
    }
}
