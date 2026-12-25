package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 瓶装末影精灵：手持玻璃瓶右键末影精灵捕捉得到（见 {@link EnderSpriteEntity}）。
 * 右键（对空气或方块均可）使用会把末影精灵放回世界，并返还一个空玻璃瓶（创造模式不消耗）。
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

    /** 对方块右键（草方块等非交互方块）：放在点击面上，并吸附到地面 */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (!(level instanceof ServerLevel serverLevel) || player == null) {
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
