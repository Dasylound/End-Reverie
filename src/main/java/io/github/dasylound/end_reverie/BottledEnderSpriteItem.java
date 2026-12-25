package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 瓶装末影精灵：手持玻璃瓶右键末影精灵捕捉得到（见 {@link EnderSpriteEntity}）。
 * 右键使用会把末影精灵放回世界前方，并返还一个空玻璃瓶（创造模式不消耗）。
 */
public class BottledEnderSpriteItem extends Item {

    /** 放出位置：玩家视线前方多少格 */
    private static final double RELEASE_DISTANCE = 1.6D;

    public BottledEnderSpriteItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        EnderSpriteEntity sprite = EndReverie.ENDER_SPRITE.get().create(serverLevel, EntitySpawnReason.BUCKET);
        if (sprite == null) {
            return InteractionResult.FAIL;
        }
        Vec3 look = player.getLookAngle();
        Vec3 spot = new Vec3(
            player.getX() + look.x * RELEASE_DISTANCE,
            player.getY() + 0.1D,
            player.getZ() + look.z * RELEASE_DISTANCE);
        sprite.snapTo(spot.x, spot.y, spot.z);
        sprite.setYRot(player.getYRot());
        sprite.setYHeadRot(player.getYRot());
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
