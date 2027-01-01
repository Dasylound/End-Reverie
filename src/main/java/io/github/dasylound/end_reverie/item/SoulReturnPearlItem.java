package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.SoulReturnPearlEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * 回魂末影珠：重生后使用，朝任意方向抛出，末影珠命中或落地后把投掷者传送回上次死亡点。
 * 没有记录死亡点（尚未死亡并重生）时无法使用、不消耗。
 */
public class SoulReturnPearlItem extends Item {

    public SoulReturnPearlItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        if (player.getLastDeathLocation().isEmpty()) {
            player.displayClientMessage(Component.translatable("message.end_reverie.soul_return_pearl.no_death")
                .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        // 与普通末影珍珠一致的抛射：视线方向 1.5 速度，受重力影响
        Projectile.spawnProjectileFromRotation(SoulReturnPearlEntity::new, serverLevel, stack, player,
            0.0F, 1.5F, 1.0F);
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL, 0.5F,
            0.4F / (serverLevel.getRandom().nextFloat() * 0.4F + 0.8F));
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.soul_return_ender_pearl.1")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.soul_return_ender_pearl.2")
            .withStyle(ChatFormatting.GRAY));
    }
}
