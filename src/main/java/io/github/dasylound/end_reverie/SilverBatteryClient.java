package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.SilverBatteryItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.InputEvent;

/**
 * 银质电池充电意图（客户端）。
 *
 * <p>原版右键流程由服务端潜行状态与方块代码共同决定结果，而潜行状态同步存在时序差
 * （Shift 与右键几乎同按、或快速连按期间），服务端可能误判。客户端拥有最准确的输入
 * 状态与准星目标，因此在原版右键处理开始前的 {@code InputEvent.InteractionKeyMappingTriggered}
 * 中显式声明意图并取消原版流程：
 * <ul>
 *   <li>手持未满电池、未按 Shift、准星指向转换器/高炉 → 发「充电」意图；</li>
 *   <li>手持电池、按住 Shift、准星指向转换器/高炉 → 发「打开界面」意图。</li>
 * </ul>
 * 意图仅在服务端确认支持（登入时 TYPE_SUPPORT 同步）后启用；不支持时完全走原版流程
 * （方块侧充电分支照常兜底）。注册为 {@code Predicate}，返回 true 即取消原版右键。
 */
public final class SilverBatteryClient {

    private SilverBatteryClient() {}

    /** 返回 true 表示取消本次原版右键处理（充电/开界面改由意图消息完成）。 */
    public static boolean onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) return false;
        if (event.getHand() != InteractionHand.MAIN_HAND) return false;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null) return false;
        if (!AccessoryNetwork.isServerSupported() || !AccessoryNetwork.isChargeSupported()) return false;

        ItemStack main = player.getMainHandItem();
        if (!SilverBatteryItem.isBattery(main)) return false;

        if (!(mc.hitResult instanceof BlockHitResult hit)
            || hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos pos = hit.getBlockPos();
        BlockEntity be = player.level().getBlockEntity(pos);
        boolean converter = be instanceof DragonBreathSilverConverterBlockEntity;
        boolean furnace = player.level().getBlockState(pos).is(Blocks.BLAST_FURNACE)
            && be instanceof AbstractFurnaceBlockEntity;
        if (!converter && !furnace) return false;

        // 距离校验与原版方块交互范围一致，超出则交给原版流程
        double maxDist = Math.max(3.0D, player.blockInteractionRange()) + 1.0D;
        Vec3 center = Vec3.atCenterOf(pos);
        if (player.getEyePosition().distanceToSqr(center) > maxDist * maxDist) return false;

        if (player.isShiftKeyDown()) {
            // Shift+右键：打开界面（与充电手势彻底解耦，不再依赖服务端潜行状态）
            AccessoryNetwork.sendBatteryIntent(SilverBatteryCharging.MODE_GUI, pos);
        } else {
            if (SilverBatteryItem.getEnergy(main) >= SilverBatteryItem.getCapacity(main)) return false;
            // 普通右键：充电
            AccessoryNetwork.sendBatteryIntent(SilverBatteryCharging.MODE_CHARGE, pos);
        }
        // 取消原版右键处理：不再有 useItemOn 包，充电/开界面由意图消息决定
        return true;
    }
}
