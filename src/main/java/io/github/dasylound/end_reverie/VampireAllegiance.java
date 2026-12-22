package io.github.dasylound.end_reverie;

import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * 银十字架契约的友方豁免判定：已缔结契约的吸血鬼及其召唤物
 * 不得把契约玩家当作目标，也不得吸取契约玩家的生命。
 */
public final class VampireAllegiance {

    public static boolean isBoundPlayer(Mob mob, LivingEntity candidate) {
        if (mob instanceof AdvancedVampireEntity vampire) {
            return vampire.isBoundPlayer(candidate);
        }
        if (mob instanceof LowerVampireEntity minion) {
            return minion.isBoundPlayer(candidate);
        }
        if (mob instanceof BloodthirstyBatEntity bat) {
            return bat.isBoundPlayer(candidate);
        }
        return false;
    }

    public static void saveAlignedPlayer(ValueOutput output, UUID alignedPlayer) {
        if (alignedPlayer != null) {
            output.putString("AlignedPlayer", alignedPlayer.toString());
        }
    }

    public static UUID readAlignedPlayer(ValueInput input) {
        return input.getString("AlignedPlayer").map(UUID::fromString).orElse(null);
    }

    public static boolean isAlignedTo(UUID alignedPlayer, Player player) {
        return alignedPlayer != null && alignedPlayer.equals(player.getUUID());
    }

    /** 保存 /stop 指令标记的友方玩家 UUID 列表 */
    public static void saveFriendlyPlayers(ValueOutput output, Collection<UUID> friendlyPlayers) {
        ValueOutput.TypedOutputList<UUID> list = output.list("FriendlyPlayers", UUIDUtil.STRING_CODEC);
        for (UUID uuid : friendlyPlayers) list.add(uuid);
    }

    /** 读取 /stop 指令标记的友方玩家 UUID 列表 */
    public static void readFriendlyPlayers(ValueInput input, Set<UUID> friendlyPlayers) {
        friendlyPlayers.clear();
        input.listOrEmpty("FriendlyPlayers", UUIDUtil.STRING_CODEC)
            .forEach(friendlyPlayers::add);
    }

    private VampireAllegiance() {}
}
