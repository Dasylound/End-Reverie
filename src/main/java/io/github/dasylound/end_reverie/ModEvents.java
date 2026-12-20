package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

    /**
     * 木镐挖坏时，50% 概率在被挖方块处掉落「摧枯朽木」。
     * BreakEvent 在扣耐久之前触发：若当前耐久 + 1 达到上限，
     * 说明这一下挖下去镐就会坏，此时和方块一起掉落材料。
     */
    @SubscribeEvent
    public static void onWoodenPickaxeBreak(BlockEvent.BreakEvent event) {
        LevelAccessor accessor = event.getLevel();
        if (accessor.isClientSide()) return; // 只在服务端处理

        ItemStack held = event.getPlayer().getMainHandItem();
        // 主手必须是原版木镐
        if (held.isEmpty() || held.getItem() != Items.WOODEN_PICKAXE) return;

        // 这一下挖下去会挖坏（挖方块固定扣 1 点耐久）
        if (held.getDamageValue() + 1 < held.getMaxDamage()) return;

        // 50% 概率，掉在被挖方块位置，和方块掉落物一起出现
        if (event.getPlayer().getRandom().nextFloat() < 0.5F) {
            Block.popResource((ServerLevel) accessor, event.getPos(),
                    EndReverie.DECAYED_WOOD.get().getDefaultInstance());
        }
    }
}
