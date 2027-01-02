package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.FormattedCleaveEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 格式化裁世之刃：创造专属武器。
 *
 * <p>面板 20 点虚空伤害（{@code end_reverie:void_damage}）；左键命中 50% 召唤 100 道闪电
 * 持续劈击 5 秒，50% 以目标为中心燃起 15×15 龙息 10 秒（每秒 50 点龙族伤害，自身免伤）；
 * 右键向前劈开 30×1000×50 的峡谷裂痕，裂痕扫过的实体直接“归于尘埃”；
 * 裂痕劈成后再左键：天裂豁口召来灌满峡谷的闪电连劈 5 秒。
 * <p>死亡回归：不消耗耐久、不消耗任何资源，享有普通裁世之刃死亡回归的全部效果，
 * 并直接终结周围所有生物、引发 100×100×50 的 TNT 式大爆炸与终焉龙晶式黑曜石/哭泣的黑曜石/末地石填充。
 */
public class FormattedCleaveBladeItem extends Item {

    public FormattedCleaveBladeItem(Properties properties) {
        super(properties);
    }

    /** 四色名：格式化（青蓝）·裁世（鎏金）之刃（银白）。 */
    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("")
            .append(Component.literal("格式化").withStyle(s -> s.withColor(0x2DE2FF)))
            .append(Component.literal("·").withStyle(s -> s.withColor(0xD4C4E8)))
            .append(Component.literal("裁世").withStyle(s -> s.withColor(0xFFD700)))
            .append(Component.literal("之刃").withStyle(s -> s.withColor(0xE2E8F0)));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(EndReverie.FORMATTED_CLEAVE_BLADE.get())) return InteractionResult.PASS;
        if (level.isClientSide()) {
            return InteractionResult.CONSUME;
        }
        FormattedCleaveEvents.tryRightClick(player, stack);
        return InteractionResult.CONSUME;
    }
}
