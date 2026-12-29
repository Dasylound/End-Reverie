package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndDragonCrystalProjectile;
import io.github.dasylound.end_reverie.EndReverie;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

/**
 * 终焉龙晶：可堆叠的末影水晶/龙形材料，也是后续合成素材。
 * 右键投掷出去，3 秒后引发终焉爆发（详见 EndDragonCrystalBlast）。
 */
public class EndDragonCrystalItem extends Item {
    public EndDragonCrystalItem(Properties properties) {
        super(properties.stacksTo(64).rarity(Rarity.EPIC).fireResistant());
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        EndDragonCrystalProjectile projectile = new EndDragonCrystalProjectile(
            EndReverie.END_DRAGON_CRYSTAL_PROJECTILE.get(), player, level, stack);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(),
            0.0F, 1.35F, 0.45F);
        level.addFreshEntity(projectile);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.9F, 0.75F);

        if (!player.isCreative()) {
            stack.shrink(1);
        }
        player.getCooldowns().addCooldown(stack, 10);
        return InteractionResult.SUCCESS;
    }
}
