package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * 记录所有已自然生成的海怪图洛美罗坐标，确保任意两只水平间隔不小于 700 格。
 * 随存档持久化，即使区块卸载也不会在附近重复刷出。
 */
public class TulomeroRegistry extends SavedData {

    /** 两只图洛美罗之间的最小水平距离（格）：周围 700 格内不生成第二只 */
    public static final int MIN_SPACING = 700;
    private static final long MIN_SPACING_SQ = (long) MIN_SPACING * MIN_SPACING;

    private static final Codec<TulomeroRegistry> CODEC = RecordCodecBuilder.create(inst ->
        inst.group(BlockPos.CODEC.listOf().fieldOf("tulomero_positions").forGetter(r -> r.positions))
            .apply(inst, TulomeroRegistry::new)
    );

    public static final SavedDataType<TulomeroRegistry> TYPE = new SavedDataType<>(
        "end_reverie_tulomero", TulomeroRegistry::new, CODEC,
        DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES
    );

    private final List<BlockPos> positions;

    public TulomeroRegistry() {
        this(new ArrayList<>());
    }

    private TulomeroRegistry(List<BlockPos> positions) {
        this.positions = new ArrayList<>(positions);
    }

    public static TulomeroRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** 距任意已登记图洛美罗是否都不少于 700 格（水平距离） */
    public static boolean hasSpacing(ServerLevel level, int x, int z) {
        for (BlockPos pos : get(level).positions) {
            long dx = x - pos.getX();
            long dz = z - pos.getZ();
            if (dx * dx + dz * dz < MIN_SPACING_SQ) {
                return false;
            }
        }
        // 同时兼顾尚未写入 SavedData 的已加载实体（刷怪蛋/指令召唤的也算）
        for (TulomeroEntity entity : level.getEntitiesOfClass(TulomeroEntity.class,
                new net.minecraft.world.phys.AABB(x - MIN_SPACING, level.getMinY(), z - MIN_SPACING,
                    x + MIN_SPACING, level.getMaxY(), z + MIN_SPACING))) {
            double dx = x - entity.getX();
            double dz = z - entity.getZ();
            if (dx * dx + dz * dz < (double) MIN_SPACING_SQ) {
                return false;
            }
        }
        return true;
    }

    /** 登记一只新生成的图洛美罗 */
    public void register(BlockPos pos) {
        positions.add(pos.immutable());
        setDirty();
    }
}
