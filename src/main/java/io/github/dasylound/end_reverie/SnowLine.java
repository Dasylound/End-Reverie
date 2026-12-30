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
 * 这里给雪线加一个全局下限 {@link #SNOW_LINE}（加低频扰动让其自然起伏）：
 * 低于雪线的位置温度被强制抬到冰点以上（见 {@code BiomeSnowLineMixin}），
 * 只有原本就是雪原/冰原/冻洋这类「永久冰冻低地」群系保留低海拔积雪。
 * 高于雪线仍按原版温度计算，所以山顶自然积雪。
 */
public final class SnowLine {
    /** 平地雪线基准高度（扰动 ±16 格）；主世界最高 y=639、主峰约 560~580。 */
    public static final int SNOW_LINE = 384;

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

    public static boolean isBelowSnowLine(BlockPos pos) {
        return pos.getY() < lineAt(pos.getX(), pos.getZ());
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
