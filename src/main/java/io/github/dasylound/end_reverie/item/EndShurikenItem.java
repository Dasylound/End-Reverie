package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.EndShurikenProjectile;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

/**
 * 末影手里剑：末地风格四臂手里剑，可堆叠 20 个。
 * 左键近战 4 点伤害；右键蓄力直线掷出（无抛物线下坠），
 * 命中造成 4 点伤害、把目标抬升 10 格并附加 1 秒「重力」效果。
 */
public class EndShurikenItem extends Item {

    private static final int MAX_CHARGE = 20;

    public EndShurikenItem(Properties properties) {
        super(properties.stacksTo(20).attributes(meleeAttributes()));
    }

    /** 玩家基础 1 点 + 3 点 = 4 点近战伤害，攻速略慢于空手。 */
    private static ItemAttributeModifiers meleeAttributes() {
        return ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                Item.BASE_ATTACK_DAMAGE_ID, 3.0D, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(
                Item.BASE_ATTACK_SPEED_ID, -1.2D, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND)
            .build();
    }

    /** 右键开始蓄力。 */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return MAX_CHARGE;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    /** 松手掷出：直线飞行、无重力下坠，消耗 1 个手里剑。 */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return false;
        int charged = Math.max(0, getUseDuration(stack, entity) - timeLeft);
        if (level.isClientSide()) return false;
        if (charged < 2) return false;

        float charge = Math.min(1.0F, charged / (float) MAX_CHARGE);
        float speed = 1.35F + 0.55F * charge;
        EndShurikenProjectile projectile = new EndShurikenProjectile(
            EndReverie.END_SHURIKEN_PROJECTILE.get(), player, level);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(),
            0.0F, speed, 0.0F);
        projectile.launchStraight();
        level.addFreshEntity(projectile);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.7F, 1.2F);
        for (int i = 0; i < 6; i++) {
            level.addParticle(ParticleTypes.PORTAL,
                player.getX(), player.getY() + 1.2D, player.getZ(),
                (level.getRandom().nextDouble() - 0.5D) * 0.4D,
                0.1D + level.getRandom().nextDouble() * 0.3D,
                (level.getRandom().nextDouble() - 0.5D) * 0.4D);
        }
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        player.releaseUsingItem();
        return true;
    }
}
