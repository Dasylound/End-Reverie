package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.MoonBowEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

import java.util.UUID;

import static io.github.dasylound.end_reverie.EndReverie.id;

/**
 * 蟾宫望月夺云：玉白色单发弓，名字为药水金色，2000 耐久自带无限，暂不可制作。
 * 箭矢 9 点伤害（夜间 18 点）；手持增加移速与一格跳跃高度；
 * 左键直接快速射出一发带击退的箭（不消耗耐久），
 * 右键长按蓄力发射钩爪快速位移（消耗 1 点耐久）。
 * 夜晚伤害翻倍，白天附带火矢 II。
 */
public class MoonPalaceBowItem extends BowItem {

    /** 箭矢伤害：9 点（夜间翻倍为 18 点）。 */
    public static final double CENTER_ARROW_DAMAGE = 9.0D;
    public static final int MAX_DURABILITY = 2000;

    public MoonPalaceBowItem(Properties properties) {
        super(properties.attributes(bowAttributes()));
    }

    /** 主手/副手持有时：移速 +20%、跳跃强度 +0.16（约多跳 1 格）、挥击 20 点伤害。 */
    private static ItemAttributeModifiers bowAttributes() {
        AttributeModifier move = new AttributeModifier(
            id("moon_palace_bow_speed"), 0.20D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        AttributeModifier jump = new AttributeModifier(
            id("moon_palace_bow_jump"), 0.16D, AttributeModifier.Operation.ADD_VALUE);
        AttributeModifier melee = new AttributeModifier(
            id("moon_palace_bow_melee"), 19.0D, AttributeModifier.Operation.ADD_VALUE);
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        for (EquipmentSlotGroup slot : new EquipmentSlotGroup[]{
            EquipmentSlotGroup.MAINHAND, EquipmentSlotGroup.OFFHAND}) {
            builder.add(Attributes.MOVEMENT_SPEED, move, slot);
            builder.add(Attributes.JUMP_STRENGTH, jump, slot);
            builder.add(Attributes.ATTACK_DAMAGE, melee, slot);
        }
        return builder.build();
    }

    /** 药水金色名称。 */
    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId()).withStyle(ChatFormatting.GOLD);
    }

    /** 右键按下进入原版拉弓状态，提供可见的蓄力动画；不消耗箭、不射箭。 */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        MoonBowEvents.ensureInfinity(player);
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    /** 松手只结束蓄力（由网络通道发射钩爪），彻底关闭原版松手射箭。 */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
        return false;
    }

    /** 左键快射：只出一发箭，带击退二，夜间伤害翻倍、白天火矢 II，不消耗耐久。 */
    public static void fireQuickArrow(ServerLevel level, Player player, ItemStack bow) {
        boolean night = MoonBowEvents.isNight(level);
        double damage = CENTER_ARROW_DAMAGE * (night ? 2.0D : 1.0D);
        Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), bow);
        arrow.setBaseDamage(damage);
        arrow.setCritArrow(false);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.getPersistentData().putString(MoonBowEvents.VOLLEY_KEY, UUID.randomUUID().toString());
        arrow.getPersistentData().putInt(MoonBowEvents.ROLE_KEY, 0);
        arrow.getPersistentData().putDouble(MoonBowEvents.DAMAGE_KEY, damage);
        if (!night) {
            arrow.setRemainingFireTicks(80);
        }
        arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 3.0F, 0.0F);
        level.addFreshEntity(arrow);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F, night ? 0.65F : 0.85F);
        EndReverie.logInfo("[MoonBow] quick arrow fired damage=" + damage);
    }
}
