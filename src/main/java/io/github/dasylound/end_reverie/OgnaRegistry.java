package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * 记录所有已生成的海龙欧格娜·古希法路莎坐标，确保任意两只水平间隔不小于 {@link #MIN_SPACING} 格。
 * 随存档持久化，即使区块卸载也不会在附近重复刷出。
 */
public class OgnaRegistry extends SavedData {

    /** 两只海龙之间的最小水平距离（格） */
    public static final int MIN_SPACING = 2000;
    private static final long MIN_SPACING_SQ = (long) MIN_SPACING * MIN_SPACING;

    private static final Codec<OgnaRegistry> CODEC = RecordCodecBuilder.create(inst ->
        inst.group(BlockPos.CODEC.listOf().fieldOf("ogna_positions").forGetter(r -> r.positions))
            .apply(inst, OgnaRegistry::new)
    );

    public static final SavedDataType<OgnaRegistry> TYPE = new SavedDataType<>(
        "end_reverie_ogna", OgnaRegistry::new, CODEC,
        DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES
    );

    private final List<BlockPos> positions;

    public OgnaRegistry() {
        this(new ArrayList<>());
    }

    private OgnaRegistry(List<BlockPos> positions) {
        this.positions = new ArrayList<>(positions);
    }

    public static OgnaRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public List<BlockPos> getPositions() {
        return List.copyOf(positions);
    }

    /** 距任意已登记海龙是否都不少于 2000 格（水平距离） */
    public static boolean hasSpacing(ServerLevel level, int x, int z) {
        for (BlockPos pos : get(level).positions) {
            long dx = x - pos.getX();
            long dz = z - pos.getZ();
            if (dx * dx + dz * dz < MIN_SPACING_SQ) {
                return false;
            }
        }
        // 兼顾尚未写入 SavedData 的已加载实体（刷怪蛋/指令召唤的也算）
        for (OgnaEntity entity : level.getEntitiesOfClass(OgnaEntity.class,
                new AABB(x - MIN_SPACING, level.getMinY(), z - MIN_SPACING,
                    x + MIN_SPACING, level.getMaxY(), z + MIN_SPACING))) {
            double dx = x - entity.getX();
            double dz = z - entity.getZ();
            if (dx * dx + dz * dz < (double) MIN_SPACING_SQ) {
                return false;
            }
        }
        return true;
    }

    /** 登记一只新生成的海龙 */
    public void register(BlockPos pos) {
        positions.add(pos.immutable());
        setDirty();
    }
}
