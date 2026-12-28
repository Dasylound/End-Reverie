package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

/**
 * 瓶装末影精灵：手持玻璃瓶右键末影精灵捕捉得到（见 {@link EnderSpriteEntity}）。
 * 普通右键方块会把整瓶摆在方块上（见 {@link PlaceableBottles}）；
 * 潜行右键方块或对空气右键会把末影精灵放回世界，并返还空玻璃瓶（创造模式不消耗）。
 */
public class BottledEnderSpriteItem extends Item {

    /** 对空气使用时，放出位置在玩家视线前方多少格 */
    private static final double RELEASE_DISTANCE = 1.6D;
    /** 落地吸附的垂直搜索半径 */
    private static final int GROUND_SEARCH = 5;

    public BottledEnderSpriteItem(Properties properties) {
        super(properties);
    }

    /** 对空气右键：放到视线前方并吸附到该列地面 */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        Vec3 look = player.getLookAngle();
        double x = player.getX() + look.x * RELEASE_DISTANCE;
        double z = player.getZ() + look.z * RELEASE_DISTANCE;
        Vec3 spot = snapToGround(serverLevel, x, player.getY() + 0.2D, z);
        return release(serverLevel, player, hand, spot);
    }

    /** 普通右键方块直接摆放瓶子；潜行右键方块才放出末影精灵 */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (!player.isSecondaryUseActive()) {
            if (player instanceof ServerPlayer serverPlayer) {
                return PlaceableBottles.tryPlace(serverPlayer, context.getHand(), PlaceableBottles.hitFrom(context));
            }
            // 客户端返回 SUCCESS，阻止 startUseItem 回退调用 use 把精灵放出来
            return PlaceableBottles.canPlaceAt(context.getLevel(), PlaceableBottles.hitFrom(context))
                ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        Direction face = context.getClickedFace();
        Vec3 hit = context.getClickLocation();
        double x = hit.x + face.getStepX() * 0.55D;
        double z = hit.z + face.getStepZ() * 0.55D;
        double y = hit.y + face.getStepY() * 0.55D;
        Vec3 spot = snapToGround(serverLevel, x, y, z);
        return release(serverLevel, player, context.getHand(), spot);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.bottled_ender_sprite")
            .withStyle(ChatFormatting.GRAY));
    }

    /** 从给定位置向下寻找可站立的地面顶面；找不到就留在给定高度（自由下落） */
    private static Vec3 snapToGround(ServerLevel level, double x, double startY, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(startY + 0.5D);
        int bottom = Mth.floor(startY) - GROUND_SEARCH;
        for (int y = top; y >= bottom; y--) {
            pos.set(bx, y, bz);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            double surface = y + shape.max(Direction.Axis.Y);
            return new Vec3(x, surface + 0.02D, z);
        }
        return new Vec3(x, startY, z);
    }

    /** 放出末影精灵 + 消耗瓶装物品 + 返还玻璃瓶 + 音效粒子 */
    private static InteractionResult release(ServerLevel serverLevel, Player player, InteractionHand hand, Vec3 spot) {
        EnderSpriteEntity sprite = EndReverie.ENDER_SPRITE.get().create(serverLevel, EntitySpawnReason.BUCKET);
        if (sprite == null) {
            return InteractionResult.FAIL;
        }
        float yaw = player.getYRot();
        sprite.snapTo(spot.x, spot.y, spot.z, yaw, 0.0F);
        sprite.setYHeadRot(yaw);
        sprite.setDeltaMovement(Vec3.ZERO);
        sprite.resetFallDistance();
        serverLevel.addFreshEntity(sprite);

        // 消耗瓶装精灵（创造模式不消耗）并返还空玻璃瓶
        ItemStack stack = player.getItemInHand(hand);
        stack.consume(1, player);
        if (!player.hasInfiniteMaterials()) {
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (!player.getInventory().add(bottle)) {
                player.drop(bottle, false);
            }
        }
        serverLevel.playSound(null, spot.x, spot.y, spot.z,
            SoundEvents.BOTTLE_EMPTY, SoundSource.NEUTRAL, 1.0F, 1.0F);
        serverLevel.playSound(null, spot.x, spot.y, spot.z,
            SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.5F, 1.6F);
        serverLevel.sendParticles(ParticleTypes.PORTAL, spot.x, spot.y + 0.4D, spot.z,
            24, 0.25D, 0.35D, 0.25D, 0.6D);
        return InteractionResult.SUCCESS;
    }
}
