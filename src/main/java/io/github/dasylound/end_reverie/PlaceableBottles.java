package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 所有玻璃瓶、药水、药引、瓶装末影精灵的通用「放置在方块上」入口。
 *
 * <p>由 {@link io.github.dasylound.end_reverie.mixin.PlaceableBottleUseMixin} 在方块交互
 * 未被方块本身消费（PASS）时调用，因此不会抢占箱子、酿造台、工作台、床、门等方块的正常交互；
 * 对空气右键仍保持原版喝药/放精灵行为。
 *
 * <p>放置位置统一为被点击方块的顶面一格，瓶子标签朝向玩家；方块实体保存原物品的完整 NBT
 * （含药水效果、自定义颜色等），破坏或右击取回时原样返还。
 * 所有药水（直饮药水 / 苍蓝生命药水 / 喷溅药水 / 滞留药水）统一为 shift+右键放置。
 */
public final class PlaceableBottles {

    private PlaceableBottles() {}

    /** UseOnContext#getHitResult 是 protected，这里用公开分量还原等价的 BlockHitResult。 */
    public static BlockHitResult hitFrom(net.minecraft.world.item.context.UseOnContext context) {
        return new BlockHitResult(context.getClickLocation(), context.getClickedFace(),
            context.getClickedPos(), context.isInside());
    }

    /**
     * Item / PotionItem 的 useOn 返回 PASS 时的统一接管：
     * 服务端直接摆放瓶子；客户端返回 SUCCESS 阻止 Minecraft.startUseItem 回退到 useItem
     * （否则药水会被预测喝掉、瓶装精灵会被放出）。
     */
    public static void handleUseOnResult(net.minecraft.world.item.context.UseOnContext context,
                                         org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue() != InteractionResult.PASS) return;
        ItemStack stack = context.getItemInHand();
        if (!PlaceableBottleColors.isBottle(stack)) return;
        Player player = context.getPlayer();
        if (!canPlaceWith(stack, player)) return;
        BlockHitResult hit = hitFrom(context);
        if (player == null || !canPlaceAt(context.getLevel(), hit)) return;
        if (player instanceof ServerPlayer serverPlayer) {
            cir.setReturnValue(tryPlace(serverPlayer, context.getHand(), hit));
        } else {
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }

    /**
     * 摆放前提：所有药水（直饮药水、苍蓝生命药水、喷溅药水、滞留药水）统一为 shift+右键才进入放置流程；
     * 平时右键仍走原版「饮用 / 投掷 / 释放滞留云」，否则 useOn 返回 SUCCESS 会拦掉这些原生行为。
     * 药引 / 玻璃瓶 / 瓶装末影精灵不是药水，仍可直接右键放置。
     */
    public static boolean canPlaceWith(ItemStack stack, Player player) {
        if (isPotion(stack) && (player == null || !player.isShiftKeyDown())) {
            return false;
        }
        return true;
    }

    /** 是否为「药水」类物品：统一要求 shift+右键才放置。 */
    public static boolean isPotion(ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.POTION)
            || stack.is(net.minecraft.world.item.Items.SPLASH_POTION)
            || stack.is(net.minecraft.world.item.Items.LINGERING_POTION)
            || stack.is(EndReverie.AZURE_LIFE_POTION.get());
    }

    /** 客户端与服务端共用的摆放条件判定：点击方块顶面是否可放置瓶子。 */
    public static boolean canPlaceAt(Level level, BlockHitResult hit) {
        if (hit == null || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return false;
        }
        BlockPos clicked = hit.getBlockPos();
        BlockState clickedState = level.getBlockState(clicked);
        if (clickedState.is(EndReverie.PLACED_BOTTLE_BLOCK.get())) {
            return false;
        }
        // 下方必须是完整碰撞方块，且上方一格可替换，避免悬空或覆盖已有方块
        if (!clickedState.isCollisionShapeFullBlock(level, clicked)) {
            return false;
        }
        return level.getBlockState(clicked.above()).canBeReplaced();
    }

    public static InteractionResult tryPlace(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (!PlaceableBottleColors.isBottle(stack) || !canPlaceWith(stack, player)
                || !canPlaceAt(player.level(), hit)) {
            return InteractionResult.PASS;
        }
        Level level = player.level();
        BlockPos clicked = hit.getBlockPos();
        BlockPos target = clicked.above();

        BlockState bottleState = EndReverie.PLACED_BOTTLE_BLOCK.get().defaultBlockState();
        if (!level.setBlock(target, bottleState, Block.UPDATE_ALL)) {
            return InteractionResult.PASS;
        }
        if (level.getBlockEntity(target) instanceof PlaceableBottleBlockEntity be) {
            ItemStack stored = stack.copy();
            stored.setCount(1);
            be.content = stored;
            be.yaw = facingYaw(player, target);
            be.syncFromContent();
            be.setChanged();
            level.sendBlockUpdated(target, bottleState, bottleState, Block.UPDATE_ALL);
            // 放置后立即补发一次，并延迟 2 tick 走专用通道同步视觉状态，
            // 避免同 tick 内打碎重放时客户端 BE 仍是空内容
            player.connection.send(ClientboundBlockEntityDataPacket.create(be));
            PlaceableBottleVisualSync.schedule((net.minecraft.server.level.ServerLevel) level, target, be);
        }
        if (!player.hasInfiniteMaterials()) {
            stack.consume(1, player);
        }
        player.swing(hand);
        level.playSound(null, target, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    /** 让瓶身正面（+Z 方向，贴标签的一面）大致朝向玩家，并带一点自然偏差。 */
    private static float facingYaw(ServerPlayer player, BlockPos target) {
        double dx = player.getX() - (target.getX() + 0.5D);
        double dz = player.getZ() - (target.getZ() + 0.5D);
        float base = (float) Math.toDegrees(Math.atan2(dx, dz));
        return base + (levelRandom(player) * 10.0F - 5.0F);
    }

    private static float levelRandom(ServerPlayer player) {
        return player.level().random.nextFloat();
    }
}
