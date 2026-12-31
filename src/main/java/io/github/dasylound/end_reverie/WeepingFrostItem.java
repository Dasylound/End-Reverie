package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * 「恸哭吧，霜天中的小世界。」——冰系技能武器。
 *
 * <p>右键：向前方 40 格内释放一排密集的冰锥（常态 8 枚、强化 11 枚），每枚冰锥对触碰到的每个敌人造成
 * 「空手攻击力 × 8」伤害；继续按住右键满 1.5 秒（30 tick）则蓄力完成，把以玩家为中心
 * 70 格内的地表方块全部替换为冰或蓝冰（持续 30 秒后自动解冻恢复）。
 *
 * <p>左键（由客户端按键上升沿经 {@link WeepingFrostNetwork} 通知服务端）：锁定周围
 * 20 格内最近的敌人，在其头顶 3 格上方生成 6 块彼此临近的雪方块落下，
 * 每块雪方块触碰到敌人造成「空手攻击力 × 4」伤害；没有目标则不生成。
 *
 * <p>周围 70 格内存在大量冰 / 蓝冰时进入强化状态：冰锥施法范围 40→56 格、数量 8→11、
 * 伤害倍率 ×8→×12；左键锁定范围 20→30 格、雪方块 6→8 块、伤害倍率 ×4→×6。
 * 具体数值与结算逻辑见 {@link WeepingFrostCombat}。
 */
public class WeepingFrostItem extends Item {
    /** 蓄力满触发 70 格冻结所需的右键按住 tick 数（1.5 秒）。 */
    public static final int CHARGE_TICKS = 30;
    /** 右键攻击（冰锥 + 蓄力冻结）冷却：120 tick = 6 秒。 */
    public static final int USE_COOLDOWN_TICKS = 120;
    /** 与弓一致的长按使用时长。 */
    public static final int USE_DURATION = 72000;

    public WeepingFrostItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isUsingItem()) {
            // 长按期间客户端/服务端会重复进来，保持蓄力状态即可
            return InteractionResult.CONSUME;
        }
        // 不检查原版物品冷却：冷却若挂在物品上，服务端 ServerPlayerGameMode.useItem 会直接拒绝右键，
        // 冷却期间按住右键就永远进不了蓄力状态。冰锥与冻结的冷却统一由 WeepingFrostCombat 按世界独立记录。
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            WeepingFrostCombat.onUse(serverPlayer, stack);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.weeping_frost.1").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.weeping_frost.2").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.weeping_frost.3").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.weeping_frost.4").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.weeping_frost.5").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.weeping_frost.6").withStyle(ChatFormatting.DARK_AQUA));
        tooltip.accept(Component.translatable("tooltip.end_reverie.weeping_frost.7").withStyle(ChatFormatting.GRAY));
    }
}
