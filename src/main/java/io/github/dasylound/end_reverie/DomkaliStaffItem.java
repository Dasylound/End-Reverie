package io.github.dasylound.end_reverie;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 多姆卡利之杖：把已驯服、退隐地下的多姆卡利虫召唤到主人身边。
 *
 * <ul>
 *   <li>右键（对空气或方块均可）：每次只从地下取出一只己方多姆卡利虫，在你身旁破土而出；
 *       若主人名下有多只，就由玩家逐次右键逐只召唤。</li>
 *   <li>潜行右键：把附近已出土的己方多姆卡利虫全部收回地下（保存当前生命值与表皮变种，可再次召唤）。</li>
 * </ul>
 */
public class DomkaliStaffItem extends Item {

    /** 搜索附近已出土己方多姆卡利虫的半径（与实体自动回地下的 64 格上限留余量） */
    private static final double ACTIVE_SEARCH_RADIUS = 96.0D;
    private static final int NORMAL_COOLDOWN = 20;
    private static final int RECALL_COOLDOWN = 10;

    public DomkaliStaffItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            int recalled = recallActive(serverLevel, player);
            if (recalled > 0) {
                player.displayClientMessage(
                    Component.translatable("message.end_reverie.domkali_worm.recalled"), false);
            } else {
                player.displayClientMessage(
                    Component.translatable("message.end_reverie.domkali_worm.none_active"), true);
            }
            player.getCooldowns().addCooldown(stack, RECALL_COOLDOWN);
            return InteractionResult.SUCCESS;
        }

        // 每次右键只从地下取出一只多姆卡利虫（有多少只都由玩家逐次右键召唤，不会一次全叫出来）
        DomkaliWormSavedData data = DomkaliWormSavedData.get(serverLevel);
        Optional<DomkaliWormSavedData.StoredWorm> stored = data.pop(player.getUUID());
        if (stored.isEmpty()) {
            player.displayClientMessage(
                Component.translatable("message.end_reverie.domkali_worm.none_stored"), true);
            return InteractionResult.CONSUME;
        }

        DomkaliWormEntity worm = EndReverie.DOMKALI_WORM.get().create(serverLevel, EntitySpawnReason.TRIGGERED);
        if (worm == null) {
            // 生成失败时把记录放回去，避免丢失
            data.add(player.getUUID(), stored.get().health(), stored.get().variant());
            return InteractionResult.FAIL;
        }
        worm.setTamedByOwner(player.getUUID());
        worm.setSwampVariant(stored.get().variant() == DomkaliWormEntity.VARIANT_SWAMP);
        worm.setHealth(Math.min(stored.get().health(), worm.getMaxHealth()));
        Vec3 spot = pickSpot(serverLevel, player);
        float yaw = DomkaliWormEntity.yawToward(spot.x, spot.z, player.getX(), player.getZ());
        worm.startSummonedEmerge(serverLevel, spot.x, spot.y, spot.z, yaw, true);
        serverLevel.addFreshEntity(worm);
        player.displayClientMessage(
            Component.translatable("message.end_reverie.domkali_worm.summoned"), false);
        // 冷却保证一次右键只结算一只，也避免长按连续刷出
        player.getCooldowns().addCooldown(stack, NORMAL_COOLDOWN);
        return InteractionResult.SUCCESS;
    }

    /** 对着方块右键时 1.21 不会回落到 use()，这里转发一次，保证对着地面也能召唤 */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        return this.use(context.getLevel(), player, context.getHand());
    }

    private static int recallActive(ServerLevel level, Player player) {
        int count = 0;
        for (DomkaliWormEntity worm : level.getEntitiesOfClass(DomkaliWormEntity.class,
                player.getBoundingBox().inflate(ACTIVE_SEARCH_RADIUS),
                w -> w.isTamedWorm() && player.getUUID().equals(w.getOwnerUuid())
                    && w.getWormState() != DomkaliWormEntity.STATE_TAME_BURY)) {
            if (!worm.isAlive()) {
                continue;
            }
            worm.recallToUnderground(level);
            count++;
        }
        return count;
    }

    private static Vec3 pickSpot(ServerLevel level, Player player) {
        Vec3 spot = DomkaliWormEntity.findGroundSpot(level, player.getX(), player.getY(), player.getZ(), 2.0D, 3.4D);
        return spot != null ? spot : player.position();
    }
}
