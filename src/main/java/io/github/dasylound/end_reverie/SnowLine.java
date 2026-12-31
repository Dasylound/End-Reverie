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
 * 保守版：雪线只抬到 240（过渡带 168~224），而不是原先跟着 560~580 主峰定的 384——
 * 抬升后的普通山大多只到 y≈180~260，384 会让它们整座山都在雪线以下、只剩极高峰沾一点雪，
 * 同时过渡带正好横切这些山体，把原本的雪坡烤成一条条零碎的裸岩。
 *
 * 做法不是按高度硬分段，而是把温度平滑地拉向一条「全局雪线 y≈{@link #SNOW_LINE}」的曲线：
 * 高度从 {@link #BLEND_START} 到 {@link #BLEND_END} 之间，混合权重 smoothstep 从 0 渐变到 1，
 * 混合目标温度 = 0.1505 − (y − 雪线)×0.00125（和原版递减率相同）。
 * - 低处（混合区以下）几乎完全是原版温度，原有低海拔雪地（雪坡/雪林/针叶林/风袭丘陵）保持原样；
 * - 混合区内温度连续上升，雪线以下逐渐无雪，没有硬水平线；
 * - 雪线以上温度继续按原版递减率下降，自然积雪。
 * 永久冰冻低地群系（雪原/冰刺/雪滩/雪针叶林/冻洋冻河）不参与，保留低海拔积雪。
 * 地表规则里雪分支用 {@code minecraft:temperature}（即 coldEnoughToSnow）判定，自动跟随这里的温度。
 */
public final class SnowLine {
    /** 高山雪线基准高度（±12 格低频起伏）。保守取 240：抬升后的普通山（y≈180~260）顶部也能积雪，山顶以上不再整片裸岩。 */
    public static final int SNOW_LINE = 240;

    /** 温度向雪线曲线过渡的起始高度（以下完全原版）。 */
    public static final int BLEND_START = 168;

    /** 过渡结束高度（以上完全按雪线曲线）。 */
    public static final int BLEND_END = 224;

    /** 原版温度递减率（每格高度降温）。 */
    private static final double LAPSE = 0.00125D;

    /** 略高于原版冰点阈值 0.15，避免浮点误差导致临界处反复。 */
    private static final double SNOW_THRESHOLD = 0.1505D;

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

    /** 该坐标的有效雪线高度（SNOW_LINE ± 12，低频起伏，避免雪线像一条直线）。 */
    public static double lineAt(int x, int z) {
        return SNOW_LINE + Biome.BIOME_INFO_NOISE.getValue(x / 80.0D, z / 80.0D, false) * 12.0D;
    }

    /**
     * 按高山雪线修正温度。返回修正后的温度；低地、永久冰冻低地或原本已足够暖时原样返回。
     */
    public static float adjust(BlockPos pos, float vanilla, boolean lowlandSnow) {
        if (lowlandSnow) return vanilla;
        int y = pos.getY();
        int x = pos.getX();
        int z = pos.getZ();
        double line = lineAt(x, z);
        double global = SNOW_THRESHOLD - (y - line) * LAPSE;
        if (global <= vanilla) return vanilla;

        // 过渡区起点也带一点空间起伏，避免一条笔直的水平过渡带
        double wobble = Biome.BIOME_INFO_NOISE.getValue(x / 64.0D, z / 64.0D, false) * 12.0D;
        double t = (y + wobble - BLEND_START) / (double) (BLEND_END - BLEND_START);
        if (t <= 0.0D) return vanilla;
        double w = t >= 1.0D ? 1.0D : t * t * (3.0D - 2.0D * t);
        return (float) (vanilla + (global - vanilla) * w);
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
