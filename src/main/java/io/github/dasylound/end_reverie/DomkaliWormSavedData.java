package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * 已驯服并退隐地下的多姆卡利虫存档：按主人 UUID 记录每只虫的生命值。
 * 存在主世界的世界存档数据里，因此主人跨维度 / 远行后依然可以用多姆卡利之杖召唤。
 */
public class DomkaliWormSavedData extends SavedData {

    /** 一只退隐地下的多姆卡利虫记录（生命值 + 表皮变种：0 普通 / 1 沼泽绿色） */
    public record StoredWorm(float health, int variant) {
        public static final Codec<StoredWorm> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.FLOAT.optionalFieldOf("health", 200.0F).forGetter(StoredWorm::health),
            Codec.INT.optionalFieldOf("variant", DomkaliWormEntity.VARIANT_NORMAL).forGetter(StoredWorm::variant)
        ).apply(inst, StoredWorm::new));

        public StoredWorm(float health) {
            this(health, DomkaliWormEntity.VARIANT_NORMAL);
        }
    }

    public static final Codec<DomkaliWormSavedData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
        Codec.unboundedMap(Codec.STRING, StoredWorm.CODEC.listOf())
            .fieldOf("worms")
            .forGetter(DomkaliWormSavedData::exportMap)
    ).apply(inst, DomkaliWormSavedData::new));

    public static final SavedDataType<DomkaliWormSavedData> TYPE = new SavedDataType<>(
        "end_reverie_domkali_worms",
        DomkaliWormSavedData::new,
        CODEC,
        DataFixTypes.SAVED_DATA_MAP_INDEX
    );

    private final Map<UUID, List<StoredWorm>> stored = new HashMap<>();

    public DomkaliWormSavedData() {
    }

    private DomkaliWormSavedData(Map<String, List<StoredWorm>> raw) {
        raw.forEach((key, list) -> {
            if (list == null || list.isEmpty()) {
                return;
            }
            try {
                this.stored.put(UUID.fromString(key), new ArrayList<>(list));
            } catch (IllegalArgumentException ignored) {
                // 忽略损坏/无效的 UUID 条目
            }
        });
    }

    private Map<String, List<StoredWorm>> exportMap() {
        Map<String, List<StoredWorm>> out = new HashMap<>();
        this.stored.forEach((id, list) -> {
            if (!list.isEmpty()) {
                out.put(id.toString(), List.copyOf(list));
            }
        });
        return out;
    }

    /** 获取挂在主世界世界存档上的数据（任意维度调用都会落到主世界那份） */
    public static DomkaliWormSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public void add(UUID owner, float health) {
        this.add(owner, health, DomkaliWormEntity.VARIANT_NORMAL);
    }

    public void add(UUID owner, float health, int variant) {
        float clamped = Math.max(1.0F, Math.min(health, 200.0F));
        int storedVariant = variant == DomkaliWormEntity.VARIANT_SWAMP
            ? DomkaliWormEntity.VARIANT_SWAMP : DomkaliWormEntity.VARIANT_NORMAL;
        this.stored.computeIfAbsent(owner, k -> new ArrayList<>()).add(new StoredWorm(clamped, storedVariant));
        this.setDirty();
    }

    public Optional<StoredWorm> pop(UUID owner) {
        List<StoredWorm> list = this.stored.get(owner);
        if (list == null || list.isEmpty()) {
            return Optional.empty();
        }
        StoredWorm worm = list.remove(0);
        if (list.isEmpty()) {
            this.stored.remove(owner);
        }
        this.setDirty();
        return Optional.of(worm);
    }
}
