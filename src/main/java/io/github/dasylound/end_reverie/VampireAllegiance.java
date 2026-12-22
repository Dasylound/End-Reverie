package io.github.dasylound.end_reverie;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * 银十字架契约的友方豁免判定：已缔结契约的吸血鬼及其召唤物
 * 不得把契约玩家当作目标，也不得吸取契约玩家的生命。
 */
public final class VampireAllegiance {

    /** 覆盖整个世界的可加载实体查询盒 */
    public static final AABB WORLD_BOX = new AABB(-3.0E7D, -3.0E7D, -3.0E7D, 3.0E7D, 3.0E7D, 3.0E7D);
    /** 玩家存档中的契约代次：每次死亡递增，用来让未加载区块的契约吸血鬼在加载后自动解绑 */
    private static final String CONTRACT_GENERATION_KEY = "EndReverieVampireContractGeneration";

    public static int getContractGeneration(Player player) {
        return player.getPersistentData().getIntOr(CONTRACT_GENERATION_KEY, 0);
    }

    public static void incrementContractGeneration(Player player) {
        CompoundTag data = player.getPersistentData();
        data.putInt(CONTRACT_GENERATION_KEY, getContractGeneration(player) + 1);
    }

    /** 契约失效时解除该玩家名下所有友方召唤物的归属 */
    public static void releaseMinions(ServerLevel level, UUID ownerUUID) {
        for (LowerVampireEntity minion : level.getEntitiesOfClass(LowerVampireEntity.class, WORLD_BOX)) {
            if (minion.isAlignedTo(ownerUUID)) minion.clearAllegiance();
        }
        for (BloodthirstyBatEntity bat : level.getEntitiesOfClass(BloodthirstyBatEntity.class, WORLD_BOX)) {
            if (bat.isAlignedTo(ownerUUID)) bat.clearAllegiance();
        }
    }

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
