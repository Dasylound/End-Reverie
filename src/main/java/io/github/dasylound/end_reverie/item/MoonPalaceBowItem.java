package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.MoonBowEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.UUID;

import static io.github.dasylound.end_reverie.EndReverie.id;

/**
 * 蟾宫望月夺云：玉白色三发弓，名字为药水金色，2000 耐久自带无限，暂不可制作。
 * 手持增加移速与一格跳跃高度；右键满蓄力齐射三箭（中 25 / 侧 5 + 击退二），
 * 中箭命中后两侧箭锁定该敌人；夜晚伤害翻倍，白天附带火矢 II。
 * 左键射出钩锁箭（50 格内钉墙并固定自身，再次左键取消）。
 */
public class MoonPalaceBowItem extends BowItem {

    /** 面板/左键挥击伤害：玩家基础 1 + 19 = 20 点。 */
    public static final double BASE_DAMAGE = 20.0D;
    public static final double CENTER_ARROW_DAMAGE = 25.0D;
    public static final double SIDE_ARROW_DAMAGE = 5.0D;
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
            id("moon_palace_bow_melee"), BASE_DAMAGE - 1.0D, AttributeModifier.Operation.ADD_VALUE);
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

    /** 弓自带弹药：不消耗背包箭矢，直接开始拉弓。 */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        MoonBowEvents.ensureInfinity(player);
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    /** 松手齐射三箭：中间 25 点、两侧各 5 点且附带击退二；夜间伤害翻倍，白天火矢 II。 */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
        if (!(entity instanceof Player player)) return false;
        int drawTicks = getUseDuration(stack, entity) - timeCharged;
        drawTicks = ForgeEventFactory.onArrowLoose(stack, level, player, drawTicks, true);
        if (drawTicks < 0) return false;
        float power = getPowerForTime(drawTicks);
        if (power < 0.1F) return false;

        if (!level.isClientSide()) {
            boolean night = MoonBowEvents.isNight(level);
            double mult = night ? 2.0D : 1.0D;
            UUID volleyId = UUID.randomUUID();
            float yaw = player.getYRot();
            float pitch = player.getXRot();

            spawnArrow(level, player, stack, volleyId, 0, yaw, pitch,
                CENTER_ARROW_DAMAGE * mult, 3.0F * power);
            spawnArrow(level, player, stack, volleyId, 1, yaw - 5.5F, pitch,
                SIDE_ARROW_DAMAGE * mult, 2.8F * power);
            spawnArrow(level, player, stack, volleyId, 2, yaw + 5.5F, pitch,
                SIDE_ARROW_DAMAGE * mult, 2.8F * power);

            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F, night ? 0.65F : 0.85F);
            stack.hurtAndBreak(1, player, player.getUsedItemHand());
        }
        player.releaseUsingItem();
        return true;
    }

    private static void spawnArrow(Level level, Player player, ItemStack bow,
                                   UUID volleyId, int role, float yaw, float pitch,
                                   double damage, float speed) {
        Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), bow);
        arrow.setBaseDamage(damage);
        arrow.setCritArrow(false);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.getPersistentData().putString(MoonBowEvents.VOLLEY_KEY, volleyId.toString());
        arrow.getPersistentData().putInt(MoonBowEvents.ROLE_KEY, role);
        arrow.getPersistentData().putDouble(MoonBowEvents.DAMAGE_KEY, damage);
        if (!MoonBowEvents.isNight(level)) {
            arrow.setRemainingFireTicks(80);
        }
        arrow.shootFromRotation(player, pitch, yaw, 0.0F, speed, 0.0F);
        level.addFreshEntity(arrow);
    }
}
