package io.github.dasylound.end_reverie;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.LogicalSide;

import java.util.Set;

/**
 * 根源药水：喝下后进入 60 秒旁观者模式；60 秒结束后自动恢复喝药前的游戏模式与坐标。
 * 原游戏模式、维度、坐标与视角写入玩家持久化 NBT，重进世界也能正常恢复。
 */
public final class RootSpectateEvents {
    private static final String NBT_KEY = "end_reverie_root_spectate";
    private static final ThreadLocal<Boolean> RESTORING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private RootSpectateEvents() {}

    private static boolean hasEffect(ServerPlayer player) {
        var holder = EndReverie.ROOT_SPECTATE.getHolder();
        if (holder.isEmpty()) return false;
        return player.getEffect(holder.get()) != null;
    }

    private static void saveOrigin(ServerPlayer player, GameType original) {
        CompoundTag data = new CompoundTag();
        data.putInt("mode", original.getId());
        data.putDouble("x", player.getX());
        data.putDouble("y", player.getY());
        data.putDouble("z", player.getZ());
        data.putFloat("yaw", player.getYRot());
        data.putFloat("pitch", player.getXRot());
        data.putString("dim", player.level().dimension().identifier().toString());
        player.getPersistentData().put(NBT_KEY, data);
        player.setGameMode(GameType.SPECTATOR);
        System.out.println("[RootSpectate] enter spectator, from=" + original
            + " dim=" + data.getStringOr("dim", "")
            + " pos=(" + player.getX() + "," + player.getY() + "," + player.getZ() + ")");
    }

    /** 获得根源效果：记录原游戏模式与喝药前坐标，并切入旁观者模式 */
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var holder = EndReverie.ROOT_SPECTATE.getHolder();
        if (holder.isEmpty() || !event.getEffectInstance().getEffect().is(holder.get())) return;
        if (event.getOldEffectInstance() != null) return; // 续杯不重置记录
        if (player.getPersistentData().contains(NBT_KEY)) return;
        saveOrigin(player, player.gameMode.getGameModeForPlayer());
    }

    /** 60 秒到时效果自然过期 */
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var holder = EndReverie.ROOT_SPECTATE.getHolder();
        if (holder.isEmpty() || !event.getEffectInstance().getEffect().is(holder.get())) return;
        restore(player);
    }

    /** 被 /effect clear 等主动移除时同样恢复 */
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var holder = EndReverie.ROOT_SPECTATE.getHolder();
        if (holder.isEmpty() || event.getEffect() != holder.get().value()) return;
        restore(player);
    }

    /** 登录兜底：若仍带有根源效果但没有记录，则按当前位置重建记录并保持旁观者 */
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (hasEffect(player) && !player.getPersistentData().contains(NBT_KEY)) {
            GameType current = player.gameMode.getGameModeForPlayer();
            GameType original = current == GameType.SPECTATOR ? GameType.SURVIVAL : current;
            saveOrigin(player, original);
        }
    }

    /** 每 0.5 秒检查：效果已消失则恢复；期间若被手动切换模式则强制保持旁观者 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.side() != LogicalSide.SERVER) return;
        if (!(event.player() instanceof ServerPlayer player)) return;
        if (player.tickCount % 10 != 0) return;
        boolean recorded = player.getPersistentData().contains(NBT_KEY);
        boolean effectPresent = hasEffect(player);
        if (recorded && !effectPresent) {
            restore(player);
        } else if (recorded && player.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
            player.setGameMode(GameType.SPECTATOR);
        } else if (!recorded && effectPresent) {
            var holder = EndReverie.ROOT_SPECTATE.getHolder();
            if (holder.isPresent()) {
                saveOrigin(player, player.gameMode.getGameModeForPlayer());
            }
        }
    }

    private static void restore(ServerPlayer player) {
        if (RESTORING.get()) return;
        if (!player.getPersistentData().contains(NBT_KEY)) return;
        CompoundTag data = player.getPersistentData().getCompoundOrEmpty(NBT_KEY);
        RESTORING.set(Boolean.TRUE);
        try {
            player.getPersistentData().remove(NBT_KEY);
            GameType targetMode = GameType.byId(data.getIntOr("mode", 0));
            if (targetMode == GameType.SPECTATOR) targetMode = GameType.SURVIVAL;

            ServerLevel targetLevel = findLevel(player, data.getStringOr("dim", ""));
            if (targetLevel == null) targetLevel = (ServerLevel) player.level();

            double x = data.getDoubleOr("x", player.getX());
            double y = data.getDoubleOr("y", player.getY());
            double z = data.getDoubleOr("z", player.getZ());
            float yaw = data.getFloatOr("yaw", player.getYRot());
            float pitch = data.getFloatOr("pitch", player.getXRot());

            player.setGameMode(targetMode);
            player.teleportTo(targetLevel, x, y, z, Set.of(), yaw, pitch, false);
            player.setDeltaMovement(0.0D, 0.0D, 0.0D);
            System.out.println("[RootSpectate] restore mode=" + targetMode
                + " dim=" + targetLevel.dimension().identifier()
                + " pos=(" + x + "," + y + "," + z + ")");
        } finally {
            RESTORING.remove();
        }
    }

    private static ServerLevel findLevel(ServerPlayer player, String dimLocation) {
        MinecraftServer server = ((ServerLevel) player.level()).getServer();
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dimLocation)) return level;
        }
        return null;
    }
}
