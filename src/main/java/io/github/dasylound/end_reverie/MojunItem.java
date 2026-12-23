package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 墨均：基础伤害 70、攻速 +10、耐久 20000。
 * 连续命中逐步提升伤害（每次 +2，上限 +50）与攻速（每次 +0.5，上限 +10），
 * 死亡 / 5 秒未命中 / 切换武器后清零；命中目标施加 5 秒「墨缚」（移动/攻击/挖掘统一降 50%）。
 */
public class MojunItem extends Item {
    public static final int COMBO_TIMEOUT_TICKS = 100;   // 5 秒
    public static final int SLOW_DURATION_TICKS = 100;   // 5 秒
    private static final int MAX_DAMAGE_STACKS = 25;     // 25 * 2 = 50
    private static final int MAX_SPEED_STACKS = 20;      // 20 * 0.5 = 10
    private static final Identifier COMBO_SPEED_MODIFIER =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_combo_attack_speed");

    private static final Map<UUID, ComboState> COMBOS = new HashMap<>();

    /** 名称专用字体：U+E000 左云纹 / U+E001 太极八卦印 / U+E002 右云纹 */
    private static final FontDescription SYMBOL_FONT =
        new FontDescription.Resource(Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_symbols"));

    private static final class ComboState {
        int hits;
        long lastHitTime;
    }

    public MojunItem(Properties properties) {
        super(properties);
    }

    /** 云纹卷角 · 墨(墨黑加粗) · 太极八卦印 · 均(纯白加粗) · 云纹卷角 */
    @Override
    public Component getName(ItemStack stack) {
        Style symbols = Style.EMPTY.withFont(SYMBOL_FONT);
        return Component.literal("\uE000").withStyle(symbols)
            .append(Component.literal("墨").withColor(0x1A1A22).withStyle(ChatFormatting.BOLD))
            .append(Component.literal("\uE001").withStyle(symbols))
            .append(Component.literal("均").withColor(0xFFFFFF).withStyle(ChatFormatting.BOLD))
            .append(Component.literal("\uE002").withStyle(symbols));
    }

    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (!(player.getMainHandItem().getItem() instanceof MojunItem)) return;

        long now = player.level().getGameTime();
        ComboState state = COMBOS.computeIfAbsent(player.getUUID(), k -> new ComboState());
        if (now - state.lastHitTime > COMBO_TIMEOUT_TICKS) state.hits = 0;
        state.hits++;
        state.lastHitTime = now;

        int damageBonus = Math.min(state.hits, MAX_DAMAGE_STACKS) * 2;
        event.setAmount(event.getAmount() + damageBonus);

        float speedBonus = Math.min(state.hits, MAX_SPEED_STACKS) * 0.5F;
        AttributeInstance speed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (speed != null) {
            speed.removeModifier(COMBO_SPEED_MODIFIER);
            speed.addOrUpdateTransientModifier(new AttributeModifier(
                COMBO_SPEED_MODIFIER, speedBonus, AttributeModifier.Operation.ADD_VALUE));
        }

        event.getEntity().addEffect(new MobEffectInstance(
            VampireEffects.INK_SLOW.getHolder().orElseThrow(), SLOW_DURATION_TICKS, 0, false, false));
    }

    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getSlot() == EquipmentSlot.MAINHAND && !(event.getTo().getItem() instanceof MojunItem)) {
            resetCombo(player);
        }
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) resetCombo(player);
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level().isClientSide()) return;
        ComboState state = COMBOS.get(player.getUUID());
        if (state != null && player.level().getGameTime() - state.lastHitTime > COMBO_TIMEOUT_TICKS) {
            resetCombo(player);
        }
    }

    private static void resetCombo(Player player) {
        COMBOS.remove(player.getUUID());
        AttributeInstance speed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (speed != null) speed.removeModifier(COMBO_SPEED_MODIFIER);
    }
}
