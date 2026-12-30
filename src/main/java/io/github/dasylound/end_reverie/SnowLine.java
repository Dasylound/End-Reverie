package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 高山雪线（配合主世界高度 704 的高山）：
 * 原版雪线是绝对高度，风袭丘陵 y≈120、针叶林 y≈160 起就积雪，山抬高之后整座山都会白掉。
 * 但原版地形（含原有低海拔雪地：雪坡、雪林、针叶林、风袭丘陵等）最高只到 y≈260~280，
 * 所以雪线下限只在 {@link #VANILLA_CEILING} 以上生效：
 * - y ≤ 280：完全按原版温度，原有低海拔积雪全部保留；
 * - 280 < y < 雪线（{@link #SNOW_LINE} ± 16）：温度被强制抬到冰点以上，露出裸岩/草坡；
 * - y ≥ 雪线：按原版温度自然积雪。
 * 只对新高山生效，不动原版地形的雪。
 */
public final class SnowLine {
    /** 平地雪线基准高度（扰动 ±16 格）；主世界最高 y=639、主峰约 560~580。 */
    public static final int SNOW_LINE = 384;

    /** 原版自然地形最高只到这里；此高度以下一律按原版温度计算，不动原有低海拔雪地。 */
    public static final int VANILLA_CEILING = 288;

    /** 低海拔也应保留积雪的永久冰冻群系（雪原/冰刺/雪滩/雪针叶林/冻洋冻河）。 */
    private static final Set<Identifier> LOWLAND_SNOW = Set.of(
        Identifier.withDefaultNamespace("snowy_plains"),
        Identifier.withDefaultNamespace("ice_spikes"),
        Identifier.withDefaultNamespace("snowy_beach"),
        Identifier.withDefaultNamespace("snowy_taiga"),
        Identifier.withDefaultNamespace("frozen_river"),
        Identifier.withDefaultNamespace("frozen_ocean"),
        Identifier.withDefaultNamespace("deep_frozen_ocean")
    );

    private static final Map<Biome, Boolean> CACHE = new IdentityHashMap<>();

    private SnowLine() {
    }

    /** 该坐标的有效雪线高度（SNOW_LINE ± 16，低频起伏，避免雪线像一条直线）。 */
    public static double lineAt(int x, int z) {
        return SNOW_LINE + Biome.BIOME_INFO_NOISE.getValue(x / 64.0D, z / 64.0D, false) * 16.0D;
    }

    /** 是否处于需要按高山雪线处理的区间：原版地形上限之上、雪线之下。 */
    public static boolean isBelowSnowLine(BlockPos pos) {
        int y = pos.getY();
        return y > VANILLA_CEILING && y < lineAt(pos.getX(), pos.getZ());
    }

    /**
     * 该群系是否属于「永久冰冻低地」。返回 null 表示当前拿不到群系注册表（如纯客户端网络环境），
     * 此时调用方应保持原版逻辑，避免误改。
     */
    public static synchronized Boolean isLowlandSnow(Biome biome) {
        Boolean cached = CACHE.get(biome);
        if (cached != null) return cached;
        if (CACHE.size() > 512) CACHE.clear();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        Identifier id = server.registryAccess().lookupOrThrow(Registries.BIOME).getKey(biome);
        if (id == null) return null;
        boolean lowland = LOWLAND_SNOW.contains(id);
        CACHE.put(biome, lowland);
        return lowland;
    }
}
