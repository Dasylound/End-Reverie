package io.github.dasylound.end_reverie.mixin;

import io.github.dasylound.end_reverie.item.SilverBatteryItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 手持银质电池右键高炉：原版 {@link AbstractFurnaceBlock#useWithoutItem} 会无条件打开界面、
 * 消费右键，物品的 {@code useOn} 永远轮不到（注意 1.21.11 中 {@code useItemOn} 位于
 * {@code BlockBehaviour} 基类且不做任何事，直接转发到本方法，因此必须注入这里）。
 * 在方块交互头部拦截：非潜行且电池未满时改为充电（抽走正在燃烧的燃料时间 × 1.5 折算）；
 * 高炉没在燃烧（没充到能量）时不取消，退回原版打开界面。
 * Shift+右键始终照常打开界面。
 */
@Mixin(AbstractFurnaceBlock.class)
public abstract class BlastFurnaceBatteryChargeMixin {

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void endReverie$batteryCharge(BlockState state, Level level, BlockPos pos,
                                          Player player, BlockHitResult hit,
                                          CallbackInfoReturnable<InteractionResult> cir) {
        ItemStack stack = player.getMainHandItem();
        if (!SilverBatteryItem.wantsCharge(player, stack)) return;
        if (state.getBlock() != Blocks.BLAST_FURNACE) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof AbstractFurnaceBlockEntity furnace)) return;

        if (!level.isClientSide()) {
            if (SilverBatteryItem.chargeFromFurnace(stack, furnace) > 0) {
                SilverBatteryItem.playChargeSound(level, pos);
                cir.setReturnValue(InteractionResult.SUCCESS);
            }
            // 没充到（炉子没在烧）：不取消，走原版打开界面
        } else {
            // 客户端预测：消费右键不打开界面；服务端没充到时仍会另行发包打开界面
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }
}
