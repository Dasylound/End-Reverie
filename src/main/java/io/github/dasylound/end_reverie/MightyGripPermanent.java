package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.LogicalSide;

/**
 * 让「怪力」成为可叠加的永久属性：
 * - 每喝一瓶怪力药水，层数 +1，攻击力 +2 × 层数（MobEffect 的修正器按 amplifier+1 自动放大）；
 * - 层数写入玩家持久化 NBT，登录、重生、切换维度、定期 tick 时自动补回对应等级；
 * - ThreadLocal 防止 addEffect -> MobEffectEvent.Added -> ensureEffect -> addEffect 无限递归。
 */
public final class MightyGripPermanent {
    private static final String LEGACY_NBT_KEY = "end_reverie_mighty_grip";
    private static final String STACKS_NBT_KEY = "end_reverie_mighty_grip_stacks";
    private static final Identifier MODIFIER_ID =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "mighty_grip_attack");
    private static final ThreadLocal<Boolean> ENSURING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private MightyGripPermanent() {}

    /** 已喝下的怪力药水瓶数（= 叠加层数） */
    private static int getStacks(Player player) {
        return player.getPersistentData().getIntOr(STACKS_NBT_KEY, 0);
    }

    private static boolean hasGrip(Player player) {
        return getStacks(player) > 0 || player.getPersistentData().getBooleanOr(LEGACY_NBT_KEY, false);
    }

    /** 按层数施加无限时长效果；amplifier = 层数 - 1，属性修正器自动算作 2.0 × (amplifier + 1) */
    private static void applyEffect(Player player, int stacks) {
        if (player.level().isClientSide()) return;
        if (ENSURING.get()) return;
        var holder = EndReverie.MIGHTY_GRIP.getHolder();
        if (holder.isEmpty()) return;
        int amplifier = Math.min(Math.max(1, stacks) - 1, MobEffectInstance.MAX_AMPLIFIER);
        MobEffectInstance current = player.getEffect(holder.get());
        var attr = player.getAttribute(Attributes.ATTACK_DAMAGE);
        boolean modifierPresent = attr != null && attr.hasModifier(MODIFIER_ID);
        if (current != null && current.isInfiniteDuration()
            && current.getAmplifier() == amplifier && modifierPresent) return;
        ENSURING.set(Boolean.TRUE);
        try {
            if (current != null) player.removeEffect(holder.get());
            player.addEffect(new MobEffectInstance(holder.get(),
                MobEffectInstance.INFINITE_DURATION, amplifier, false, false, true));
        } finally {
            ENSURING.remove();
        }
    }

    private static void ensureEffect(Player player) {
        applyEffect(player, Math.max(1, getStacks(player)));
    }

    /** 喝完一瓶怪力药水：层数 +1，并刷新对应等级 */
    public static void onPotionFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        ItemStack stack = event.getItem();
        if (!stack.is(Items.POTION)) return;
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return;
        var holder = EndReverie.MIGHTY_POTION.getHolder();
        if (holder.isEmpty() || !contents.is(holder.get())) return;
        int stacks = Math.min(getStacks(player) + 1, MobEffectInstance.MAX_AMPLIFIER + 1);
        player.getPersistentData().putBoolean(LEGACY_NBT_KEY, true);
        player.getPersistentData().putInt(STACKS_NBT_KEY, stacks);
        applyEffect(player, stacks);
        System.out.println("[MightyGrip] stacks=" + stacks
            + " amplifier=" + Math.min(stacks - 1, MobEffectInstance.MAX_AMPLIFIER)
            + " attackBonus=" + (2.0D * stacks));
    }

    /** 首次获得怪力效果（喝药或指令）时写入永久标记；层数由喝药完成事件递增 */
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        var holder = EndReverie.MIGHTY_GRIP.getHolder();
        if (holder.isEmpty() || !event.getEffectInstance().getEffect().is(holder.get())) return;
        if (ENSURING.get()) return;
        if (hasGrip(player)) return;
        player.getPersistentData().putBoolean(LEGACY_NBT_KEY, true);
    }

    /** 旧存档迁移：以前只有 boolean 标记，视为已叠 1 层 */
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        var data = player.getPersistentData();
        if (data.getBooleanOr(LEGACY_NBT_KEY, false) && !data.contains(STACKS_NBT_KEY)) {
            data.putInt(STACKS_NBT_KEY, 1);
        }
        if (hasGrip(player)) ensureEffect(player);
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        Player player = event.getEntity();
        if (hasGrip(player)) ensureEffect(player);
    }

    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof Player player)) return;
        if (event.getLevel().isClientSide()) return;
        if (hasGrip(player)) ensureEffect(player);
    }

    /** 兜底：每 5 秒检查一次，防止 /effect clear 或死亡/维度切换导致等级或属性丢失 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.side() != LogicalSide.SERVER) return;
        Player player = event.player();
        if (!hasGrip(player)) return;
        if (player.tickCount % 100 != 0) return;
        ensureEffect(player);
    }
}
