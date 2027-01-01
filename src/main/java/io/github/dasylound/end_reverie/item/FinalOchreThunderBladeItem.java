package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.FinalBladeEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 龙炎·终末赭霆裁世：末地、地狱与天雷熔铸的重型长刀。
 *
 * <p>物品自身只承载「两颗绑定终焉龙晶」的状态与右键入口，全部战斗机制集中在
 * {@link FinalBladeEvents}。正常挥刀与技能释放不消耗耐久；
 * 每引爆一颗龙晶损一半耐久，两颗耗尽由 {@code broken_final_ochre_thunder_blade} 接替。
 */
public class FinalOchreThunderBladeItem extends Item {

    public static final String TAG_CRYSTALS = "end_reverie_final_crystals";
    public static final int MAX_CRYSTALS = 2;

    public FinalOchreThunderBladeItem(Properties properties) {
        super(properties);
    }

    /**
     * 读取当前绑定的终焉龙晶数量（0~2）。
     * 未带自定义标签的裸物品（创造栏、/give、旧存档）默认视为满两颗龙晶，
     * 避免任何途径取得的裁世之刃变成「无龙晶空壳」；显式写入 0 仍代表已耗尽。
     */
    public static int getCrystals(ItemStack stack) {
        if (!stack.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return 0;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.contains(TAG_CRYSTALS)) return MAX_CRYSTALS;
        return Math.max(0, Math.min(MAX_CRYSTALS, tag.getIntOr(TAG_CRYSTALS, MAX_CRYSTALS)));
    }

    /** 写入绑定的终焉龙晶数量（0~2），并同步耐久刻度。 */
    public static void setCrystals(ItemStack stack, int count) {
        int clamped = Math.max(0, Math.min(MAX_CRYSTALS, count));
        CustomData.update(DataComponents.CUSTOM_DATA, stack,
            tag -> tag.putInt(TAG_CRYSTALS, clamped));
        updateDurabilityForCrystals(stack, clamped);
    }

    /**
     * 耐久随龙晶同步：2 颗 = 满耐久，1 颗 = 一半耐久，0 颗 = 转为破损的裁世之刃。
     * 若物品未带 MAX_DAMAGE 组件则跳过。
     */
    public static void updateDurabilityForCrystals(ItemStack stack, int count) {
        Integer max = stack.get(DataComponents.MAX_DAMAGE);
        if (max == null || max <= 0) return;
        int damage = switch (count) {
            case 2 -> 0;
            case 1 -> max / 2;
            default -> max;
        };
        stack.setDamageValue(Math.min(max, damage));
    }

    /** 创建一把绑定满两颗终焉龙晶的完好裁世之刃。 */
    public static ItemStack createFull() {
        ItemStack stack = new ItemStack(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get());
        setCrystals(stack, MAX_CRYSTALS);
        return stack;
    }

    /**
     * 四色名：龙炎（赤红）·终末（幽紫）赭霆（雷蓝）裁世（鎏金）。
     * 逐段着色直接写进 Component，物品栏、悬浮提示、聊天与死亡播报全部生效。
     */
    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("")
            .append(Component.literal("龙炎").withStyle(s -> s.withColor(0xFF453A)))
            .append(Component.literal("·").withStyle(s -> s.withColor(0xD4C4E8)))
            .append(Component.literal("终末").withStyle(s -> s.withColor(0xA855F7)))
            .append(Component.literal("赭霆").withStyle(s -> s.withColor(0x38BDF8)))
            .append(Component.literal("裁世").withStyle(s -> s.withColor(0xFFD700)));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(EndReverie.FINAL_OCHRE_THUNDER_BLADE.get())) return InteractionResult.PASS;
        // 客户端仅播挥砍动画，由服务端 use 包做权威裁决，避免双触发
        if (level.isClientSide()) {
            FinalBladeEvents.onClientSlashPressed();
            return InteractionResult.CONSUME;
        }
        FinalBladeEvents.tryRightClickSlash(player, stack);
        return InteractionResult.CONSUME;
    }

}
