package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 雪国胜利之剑神龛的长久记录（保存在主世界存档数据里）：
 * <ul>
 *   <li>曾主动激怒过冰雪女皇的玩家（一旦记录永久保留，拔剑条件之一）；</li>
 *   <li>每名玩家击杀绝望冰雕的位置记录（同一坐标附近重复击杀只保留有界数量），
 *       拔剑时用来判断该玩家是否亲手清除了该冰原的绝望冰雕。</li>
 * </ul>
 */
public class SnowlandVictoryShrineData extends SavedData {

    /** 一条击杀记录：玩家 + 绝望冰雕死亡位置。 */
    public record SculptureKill(UUID player, BlockPos pos) {
    }

    private static final int MAX_KILLS_PER_PLAYER = 512;

    private static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(UUID::fromString, UUID::toString);
    private static final Codec<SculptureKill> KILL_CODEC = RecordCodecBuilder.create(inst -> inst.group(
        UUID_CODEC.fieldOf("player").forGetter(SculptureKill::player),
        BlockPos.CODEC.fieldOf("pos").forGetter(SculptureKill::pos)
    ).apply(inst, SculptureKill::new));

    private static final Codec<SnowlandVictoryShrineData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
        UUID_CODEC.listOf().optionalFieldOf("angered_queen", List.of())
            .forGetter(data -> List.copyOf(data.angeredQueen)),
        KILL_CODEC.listOf().optionalFieldOf("sculpture_kills", List.of())
            .forGetter(data -> List.copyOf(data.sculptureKills))
    ).apply(inst, SnowlandVictoryShrineData::new));

    public static final SavedDataType<SnowlandVictoryShrineData> TYPE = new SavedDataType<>(
        "end_reverie_victory_shrine", SnowlandVictoryShrineData::new, CODEC,
        DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES
    );

    private final Set<UUID> angeredQueen;
    private final List<SculptureKill> sculptureKills;

    public SnowlandVictoryShrineData() {
        this(List.of(), List.of());
    }

    private SnowlandVictoryShrineData(List<UUID> angeredQueen, List<SculptureKill> sculptureKills) {
        this.angeredQueen = new HashSet<>(angeredQueen);
        this.sculptureKills = new ArrayList<>(sculptureKills);
    }

    /** 所有维度共用主世界的数据存储，保证玩家在任何维度激怒女皇后记录都能被拔剑逻辑读到。 */
    public static SnowlandVictoryShrineData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public void markQueenAngered(UUID player) {
        if (this.angeredQueen.add(player)) {
            this.setDirty();
        }
    }

    public boolean hasAngeredQueen(UUID player) {
        return this.angeredQueen.contains(player);
    }

    public void recordSculptureKill(UUID player, BlockPos pos) {
        this.sculptureKills.add(new SculptureKill(player, pos.immutable()));
        int own = 0;
        for (SculptureKill kill : this.sculptureKills) {
            if (kill.player().equals(player)) {
                own++;
            }
        }
        // 每名玩家只保留最近 512 条击杀位置，避免长年游玩后存档数据无限增长
        Iterator<SculptureKill> it = this.sculptureKills.iterator();
        while (own > MAX_KILLS_PER_PLAYER && it.hasNext()) {
            if (it.next().player().equals(player)) {
                it.remove();
                own--;
            }
        }
        this.setDirty();
    }

    /** 玩家是否在 center 周围 radius 格（水平距离）内击杀过绝望冰雕。 */
    public boolean hasSculptureKillNear(UUID player, BlockPos center, double radius) {
        double r2 = radius * radius;
        double cx = center.getX() + 0.5D;
        double cz = center.getZ() + 0.5D;
        for (SculptureKill kill : this.sculptureKills) {
            if (!kill.player().equals(player)) {
                continue;
            }
            double dx = kill.pos().getX() + 0.5D - cx;
            double dz = kill.pos().getZ() + 0.5D - cz;
            if (dx * dx + dz * dz <= r2) {
                return true;
            }
        }
        return false;
    }
}
