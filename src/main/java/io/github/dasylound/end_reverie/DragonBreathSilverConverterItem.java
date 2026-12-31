package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/** 龙息银质信号源转换器的方块物品：带三条功能说明提示。 */
public class DragonBreathSilverConverterItem extends BlockItem {
    public DragonBreathSilverConverterItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.dragon_breath_silver_converter.1")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.dragon_breath_silver_converter.2")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.dragon_breath_silver_converter.3")
            .withStyle(ChatFormatting.GRAY));
    }
}
