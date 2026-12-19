package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;

/**
 * 事件监听：在良田上收割成熟作物时，额外掉落一份（产量翻倍）。
 * 作物是左键破坏收割，所以用方块破坏事件 BreakEvent。
 */
public final class ModEvents {
    private ModEvents() {}

    @SubscribeEvent
    public static void onBreakCrop(BlockEvent.BreakEvent event) {
        LevelAccessor level = event.getLevel();
        if (level.isClientSide()) return; // 只在服务端处理

        BlockPos pos = event.getPos();
        BlockState cropState = event.getState();

        // 被破坏的必须是成熟作物
        if (!(cropState.getBlock() instanceof CropBlock cropBlock) || !cropBlock.isMaxAge(cropState)) return;

        // 作物下方必须是良田
        BlockState below = level.getBlockState(pos.below());
        if (!(below.getBlock() instanceof RichSoilBlock)) return;

        ServerLevel serverLevel = (ServerLevel) level;

        // 拿到这份作物正常会掉的东西，再额外掉一份
        for (ItemStack drop : Block.getDrops(cropState, serverLevel, pos, null, event.getPlayer(), event.getPlayer().getMainHandItem())) {
            Block.popResource(serverLevel, pos, drop.copy());
        }
    }
}
