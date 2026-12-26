package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.AbyssalBowEvents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * 渊海重弓：自带重型箭矢，无需消耗普通箭。
 * 拉弓时长与速度沿用原版 BowItem（拉弓速度正常），但拉弓期间玩家被定身。
 * 满拉后发射 40 点基础伤害的重型箭，附带水流、减速、流血、3×3 破坏与 5 秒必中锁定。
 */
public class AbyssalHeavyBowItem extends BowItem {

    public AbyssalHeavyBowItem(Properties properties) {
        super(properties);
    }

    /** 弓自带弹药：不检查背包里是否有箭，直接开始拉弓。 */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
        if (!(entity instanceof Player player)) return false;
        int drawTicks = getUseDuration(stack, entity) - timeCharged;
        drawTicks = ForgeEventFactory.onArrowLoose(stack, level, player, drawTicks, true);
        if (drawTicks < 0) return false;
        float power = getPowerForTime(drawTicks);
        if (power < 0.1F) return false;

        if (!level.isClientSide()) {
            Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), stack);
            arrow.setBaseDamage(AbyssalBowEvents.ARROW_DAMAGE);
            arrow.setCritArrow(false);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            arrow.getPersistentData().putBoolean(AbyssalBowEvents.ARROW_TAG, true);
            arrow.shootFromRotation(player, player.getXRot(), player.getYRot(),
                0.0F, 3.0F * power, 1.0F);
            level.addFreshEntity(arrow);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F, 0.7F);
            stack.hurtAndBreak(1, player, player.getUsedItemHand());
        }
        player.releaseUsingItem();
        return true;
    }
}
