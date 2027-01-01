package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.item.SilverBatteryItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * 银质电池充电意图（服务端）。
 *
 * <p>客户端拥有最准确的输入状态（Shift 是否按住）与准星目标，因此充电/打开界面的
 * 决策在客户端完成，经 {@link AccessoryNetwork} 的 TYPE_CHARGE 消息显式声明：
 * <ul>
 *   <li>mode=0 充电：客户端已确认「手持未满电池、未按 Shift、准星指向转换器/高炉」，
 *       服务端校验后直接充电；若实际没充到能量（如高炉没在烧），退回打开方块界面；</li>
 *   <li>mode=1 打开界面：客户端已确认「手持电池、按住 Shift」，服务端校验后打开界面。</li>
 * </ul>
 * 两条消息都在客户端取消原版右键后发送，因此不存在与原版 useItemOn 包的顺序竞争，
 * 也不再依赖服务端潜行状态的同步时机。旧版客户端（无此消息）仍走方块侧充电分支，行为不变。
 */
public final class SilverBatteryCharging {

    /** 意图模式：充电。 */
    public static final byte MODE_CHARGE = 0;
    /** 意图模式：打开方块界面。 */
    public static final byte MODE_GUI = 1;

    private SilverBatteryCharging() {}

    /** 玩家登入时告知客户端：服务端支持 TYPE_CHARGE 充电意图消息。 */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AccessoryNetwork.sendChargeSupport(player);
        }
    }

    /** 服务端处理客户端的充电/开界面意图。 */
    public static void onIntent(ServerPlayer player, byte mode, BlockPos pos) {
        if (player == null || pos == null) return;
        ItemStack main = player.getMainHandItem();
        if (!SilverBatteryItem.isBattery(main)) return;

        Level level = player.level();
        if (!level.isLoaded(pos)) return;
        // 距离校验：目标方块中心须在原版方块交互范围内，防作弊
        double maxDist = Math.max(3.0D, player.blockInteractionRange()) + 1.0D;
        Vec3 center = Vec3.atCenterOf(pos);
        if (player.getEyePosition().distanceToSqr(center) > maxDist * maxDist) return;

        BlockEntity be = level.getBlockEntity(pos);
        boolean converter = be instanceof DragonBreathSilverConverterBlockEntity;
        boolean furnace = level.getBlockState(pos).is(Blocks.BLAST_FURNACE)
            && be instanceof AbstractFurnaceBlockEntity;
        if (!converter && !furnace) return;

        if (mode == MODE_GUI) {
            player.openMenu((MenuProvider) be);
            return;
        }
        if (mode != MODE_CHARGE) return;

        int gained = converter
            ? SilverBatteryItem.chargeFromConverter(main, (DragonBreathSilverConverterBlockEntity) be)
            : SilverBatteryItem.chargeFromFurnace(main, (AbstractFurnaceBlockEntity) be);
        if (gained > 0) {
            SilverBatteryItem.playChargeSound(level, pos);
        } else if (be instanceof MenuProvider menu) {
            // 没充到能量（如高炉没在烧 / 电池已满）：退回打开方块界面
            player.openMenu(menu);
        }
    }
}
