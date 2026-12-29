package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * 「于寒冬时至死不渝守护雪国的胜利之剑」（简称「雪国胜利之剑」）。
 *
 * <p>手持时短按右键：向前方发射一道冰蓝色光炮（半径 0.5 格），沿途破坏可破坏方块，
 * 并对穿过的敌人造成 {@code (玩家基础攻击力 + 1) × 10} 伤害。
 *
 * <p>按左键：将剑切换为浮空的「剑灵」实体状态（无敌）。剑会漂浮在玩家身边，
 * 并自动锁定玩家准星方向上的敌人；锁定后按右键，剑会飞到敌人身边横扫攻击；
 * 再次按左键退出该状态。剑灵状态下不按按键时，若有攻击即将落到玩家身上，
 * 剑会自动飞到玩家即将受击方向的身前挡下这次伤害（5 秒内最多格挡 1 次）。
 */
public class SnowlandVictorySwordItem extends Item {
    /** 光炮右键冷却：10 tick = 0.5 秒。 */
    public static final int BEAM_COOLDOWN_TICKS = 10;

    public SnowlandVictorySwordItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (SnowlandVictoryCombat.hasActiveSword(serverPlayer)) {
                // 剑灵状态下右键：命令剑飞向锁定的敌人横扫
                SnowlandVictoryCombat.orderStrike(serverPlayer);
            } else {
                SnowlandVictoryCombat.fireBeam(serverPlayer, player.getItemInHand(hand));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.end_reverie.snowland_victory_sword.short")
            .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.snowland_victory_sword.1")
            .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.snowland_victory_sword.2")
            .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.snowland_victory_sword.3")
            .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.snowland_victory_sword.4")
            .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.snowland_victory_sword.5")
            .withStyle(ChatFormatting.DARK_AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.snowland_victory_sword.6")
            .withStyle(ChatFormatting.GRAY));
    }
}
