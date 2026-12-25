package io.github.dasylound.end_reverie;

import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.LogicalSide;

/**
 * 让「怪力」成为真正的永久属性：
 * - 玩家获得怪力效果时写入持久化 NBT；
 * - 登录、重生、切换维度、定期 tick 时若标记存在则自动补回无限时长效果。
 */
public final class MightyGripPermanent {
    private static final String NBT_KEY = "end_reverie_mighty_grip";
    private static final Identifier MODIFIER_ID =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "mighty_grip_attack");

    private MightyGripPermanent() {}

    private static boolean hasGrip(Player player) {
        return player.getPersistentData().getBooleanOr(NBT_KEY, false);
    }

    private static void grant(Player player) {
        player.getPersistentData().putBoolean(NBT_KEY, true);
        ensureEffect(player);
    }

    private static void ensureEffect(Player player) {
        if (player.level().isClientSide()) return;
        var holder = EndReverie.MIGHTY_GRIP.getHolder();
        if (holder.isEmpty()) return;
        MobEffectInstance current = player.getEffect(holder.get());
        if (current != null && current.isInfiniteDuration()) return;
        // 无限时长、无粒子、显示效果图标
        player.addEffect(new MobEffectInstance(holder.get(),
            MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
    }

    /** 喝下怪力药水（或指令给予怪力效果）后永久记录 */
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        var holder = EndReverie.MIGHTY_GRIP.getHolder();
        if (holder.isEmpty() || !event.getEffectInstance().getEffect().is(holder.get())) return;
        grant(player);
    }

    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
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

    /** 兜底：每 5 秒检查一次，防止 /effect clear 等情况导致属性丢失 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.side() != LogicalSide.SERVER) return;
        Player player = event.player();
        if (!hasGrip(player)) return;
        if (player.tickCount % 100 != 0) return;
        var holder = EndReverie.MIGHTY_GRIP.getHolder();
        if (holder.isEmpty()) return;
        MobEffectInstance current = player.getEffect(holder.get());
        if (current == null || !current.isInfiniteDuration()) {
            ensureEffect(player);
        }
        // 属性修正也做一次幂等校验（死亡/维度切换后属性重载的兜底）
        var attr = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (attr != null && !attr.hasModifier(MODIFIER_ID)) {
            ensureEffect(player);
        }
    }
}
