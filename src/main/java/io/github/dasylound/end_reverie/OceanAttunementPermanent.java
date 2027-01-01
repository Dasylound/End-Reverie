package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.LogicalSide;

/**
 * 让「海洋庇佑」与「水肺」成为真正的永久属性：
 * - 玩家获得海洋庇佑效果时写入持久化 NBT；
 * - 登录、重生、切换维度、定期 tick 时若标记存在则自动补回无限时长的海洋庇佑与水肺。
 */
public final class OceanAttunementPermanent {
    private static final String NBT_KEY = "end_reverie_ocean_attunement";
    /** 防止 addEffect -> MobEffectEvent.Added -> ensureEffect -> addEffect 无限递归 */
    private static final ThreadLocal<Boolean> ENSURING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private OceanAttunementPermanent() {}

    /** 玩家是否已获得海洋药水（永久水肺 + 海洋生物和平） */
    public static boolean hasAttunement(Player player) {
        return player != null && player.getPersistentData().getBooleanOr(NBT_KEY, false);
    }

    /** 客户端可见判定：优先读同步的持久化标记，其次读同步到客户端的无限时长海洋庇佑效果。 */
    public static boolean hasAttunementOnClient(Player player) {
        if (player == null) return false;
        if (hasAttunement(player)) return true;
        if (!EndReverie.OCEAN_ATTUNEMENT.isPresent()) return false;
        var holder = EndReverie.OCEAN_ATTUNEMENT.getHolder();
        return holder.isPresent() && player.hasEffect(holder.get());
    }

    private static void grant(Player player) {
        player.getPersistentData().putBoolean(NBT_KEY, true);
        ensureEffect(player);
    }

    private static void ensureEffect(Player player) {
        if (player.level().isClientSide()) return;
        if (ENSURING.get()) return;
        ENSURING.set(Boolean.TRUE);
        try {
            var holder = EndReverie.OCEAN_ATTUNEMENT.getHolder();
            if (holder.isEmpty()) return;
            MobEffectInstance current = player.getEffect(holder.get());
            if (current == null || !current.isInfiniteDuration()) {
                player.addEffect(new MobEffectInstance(holder.get(),
                    MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
            }
            MobEffectInstance breath = player.getEffect(MobEffects.WATER_BREATHING);
            if (breath == null || !breath.isInfiniteDuration()) {
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,
                    MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
            }
        } finally {
            ENSURING.remove();
        }
    }

    /** 喝下海洋药水（或指令给予海洋庇佑效果）后永久记录 */
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        var holder = EndReverie.OCEAN_ATTUNEMENT.getHolder();
        if (holder.isEmpty() || !event.getEffectInstance().getEffect().is(holder.get())) return;
        // 已永久记录时，不再对补发/自身授予的无限时长效果重复 grant
        if (hasAttunement(player) && event.getEffectInstance().isInfiniteDuration()) return;
        if (ENSURING.get()) return;
        grant(player);
    }

    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (hasAttunement(player)) ensureEffect(player);
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        Player player = event.getEntity();
        if (hasAttunement(player)) ensureEffect(player);
    }

    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof Player player)) return;
        if (event.getLevel().isClientSide()) return;
        if (hasAttunement(player)) ensureEffect(player);
    }

    /** 兜底：每 5 秒检查一次，防止 /effect clear 等情况导致永久效果丢失 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.side() != LogicalSide.SERVER) return;
        Player player = event.player();
        if (!hasAttunement(player)) return;
        if (player.tickCount % 100 != 0) return;
        ensureEffect(player);
    }
}
