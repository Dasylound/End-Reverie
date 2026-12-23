package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * 记录每个该隐墓地群系区域已生成的城堡中心，保证「每个该隐墓地群系只有一座该隐族城堡」。
 * 判定方式：沿两城堡中心连线按 24 格步长采样群系（纯噪声，不加载区块），
 * 若 ≥85% 采样点都落在 cain_graveyard，则视为同一片墓地、拒绝再放第二座。
 */
public class CainCastleRegistry extends SavedData {

    private static final Codec<CainCastleRegistry> CODEC = RecordCodecBuilder.create(inst ->
        inst.group(BlockPos.CODEC.listOf().fieldOf("castles").forGetter(r -> r.castles))
            .apply(inst, CainCastleRegistry::new)
    );

    public static final SavedDataType<CainCastleRegistry> TYPE = new SavedDataType<>(
        "end_reverie_cain_castles", CainCastleRegistry::new, CODEC,
        DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES
    );

    private final List<BlockPos> castles;

    public CainCastleRegistry() {
        this(new ArrayList<>());
    }

    private CainCastleRegistry(List<BlockPos> castles) {
        this.castles = new ArrayList<>(castles);
    }

    public static CainCastleRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** 水平方向上到最近已登记城堡中心的距离；无城堡时返回 Double.MAX_VALUE */
    public static double distanceToNearestCastle(ServerLevel level, int x, int z) {
        double best = Double.MAX_VALUE;
        for (BlockPos castle : get(level).castles) {
            double dx = x - castle.getX();
            double dz = z - castle.getZ();
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d < best) best = d;
        }
        return best;
    }

    /** 返回 true 表示允许在此处放置城堡；false 表示同片墓地已有城堡 */
    public boolean tryRegister(ServerLevel level, BlockPos center) {
        for (BlockPos existing : castles) {
            // 同一座城堡的逐区块 postProcess 重复调用：放行但不重复登记
            if (existing.distSqr(center) < 32L * 32L) {
                return true;
            }
            if (sameGraveyard(level, existing, center)) {
                return false;
            }
        }
        castles.add(center.immutable());
        setDirty();
        return true;
    }

    private static boolean sameGraveyard(ServerLevel level, BlockPos a, BlockPos b) {
        int dx = b.getX() - a.getX();
        int dz = b.getZ() - a.getZ();
        int dist = Math.max(Math.abs(dx), Math.abs(dz));
        if (dist > 4096) {
            return false;
        }
        int steps = Math.max(4, dist / 24);
        int hits = 0;
        for (int i = 0; i <= steps; i++) {
            int x = a.getX() + Math.round(dx * (float) i / steps);
            int z = a.getZ() + Math.round(dz * (float) i / steps);
            if (isGraveyardAt(level, x, z)) {
                hits++;
            }
        }
        return hits >= (steps + 1) * 0.85F;
    }

    /** 用世界生成噪声直接采样群系，避免触发未加载区块 */
    public static boolean isGraveyardAt(ServerLevel level, int x, int z) {
        var cache = level.getChunkSource();
        var gen = cache.getGenerator();
        int y = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
            level, cache.randomState());
        net.minecraft.core.Holder<Biome> biome = gen.getBiomeSource().getNoiseBiome(
            QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
            cache.randomState().sampler()
        );
        return biome.is(CainGraveyard.BIOME_KEY);
    }
}
