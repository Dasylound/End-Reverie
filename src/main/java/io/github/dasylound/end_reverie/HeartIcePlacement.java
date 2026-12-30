package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * 自然冰结构（冰刺 / 冰山 / 冰堆）中「含冰原之心的冰」的生成逻辑。
 *
 * <p>只有三种原版世界生成特征放置的冰方块参与：{@code IceSpikeFeature}（冰柱/冰锥）、
 * {@code IcebergFeature}（冰山）、{@code BlockPileFeature}（冰堆，配置为浮冰/蓝冰时）。
 * 整根冰柱 / 整座冰山 / 整个冰堆只掷一次骰：命中概率 {@value #ONE_IN} 分之一，
 * 命中后整个结构里只会出现 <b>一个</b>含冰原之心的冰，并且优先埋在结构内部
 * （邻接冰方块最多的位置），而不是表面。
 *
 * <p>实现方式：特征放置开始时以「世界种子 + 特征原点坐标」做确定性掷骰，命中才记录
 * 本次特征放置的候选冰方块坐标；不改写任何方块，以免影响冰山后续的雕刻/平滑算法。
 * 特征 {@code place} 返回前再统一挑一个位置替换，替换前再次确认该位置仍是冰方块。
 * 所有读写都在生成该区块的 {@link WorldGenLevel}（{@code WorldGenRegion}）上进行，
 * 线程安全且不触发区块加载。
 *
 * <p>概率与选点都使用确定性哈希，不消耗特征的随机数序列，因此不会改变冰刺/冰山的
 * 原有形状，同一世界同一结构的判定也保持稳定。
 */
public final class HeartIcePlacement {

    /** 每根冰柱 / 每座冰山 / 每个冰堆的命中概率分母：1/1000 */
    public static final int ONE_IN = 1000;

    /** 当前线程（世界生成线程）的一次特征放置会话 */
    private static final class Session {
        boolean hit;
        long seed;
        BlockPos origin;
        final List<BlockPos> candidates = new ArrayList<>();
    }

    private static final ThreadLocal<Session> CURRENT = ThreadLocal.withInitial(Session::new);

    private HeartIcePlacement() {
    }

    /**
     * 特征开始放置：以「世界种子 + 特征原点」掷一次骰，整根冰柱/冰山/冰堆共用这一次结果。
     */
    public static void begin(WorldGenLevel level, BlockPos origin) {
        Session s = CURRENT.get();
        s.candidates.clear();
        s.seed = level.getSeed();
        s.origin = origin.immutable();
        s.hit = roll(s.seed, s.origin);
    }

    /**
     * 记录一次方块放置。只有本次结构掷骰命中、写入目标是 {@link WorldGenLevel}、
     * 且方块是冰类方块时才记录坐标。
     */
    public static void record(Object levelWriter, BlockPos pos, BlockState state) {
        if (!(levelWriter instanceof WorldGenLevel)) {
            return;
        }
        Session s = CURRENT.get();
        if (!s.hit || !isHostIce(state)) {
            return;
        }
        s.candidates.add(pos.immutable());
    }

    /** 特征放置结束：命中时从仍然存活的候选冰方块中挑一个最靠内部的替换为含冰原之心的冰 */
    public static void finish(WorldGenLevel level) {
        Session s = CURRENT.get();
        if (!s.hit || s.candidates.isEmpty()) {
            s.candidates.clear();
            return;
        }
        List<BlockPos> alive = new ArrayList<>(s.candidates.size());
        for (BlockPos pos : s.candidates) {
            if (isHostIce(level.getBlockState(pos))) {
                alive.add(pos);
            }
        }
        s.candidates.clear();
        if (alive.isEmpty()) {
            return;
        }
        BlockPos chosen = pickInterior(level, alive, s.seed, s.origin);
        level.setBlock(chosen, EndReverie.HEART_ICE.get().defaultBlockState(), 3);
    }

    /** 可作为容器的自然冰方块：冰、浮冰、蓝冰（冰刺/冰山/冰堆实际只放后两种） */
    public static boolean isHostIce(BlockState state) {
        return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE);
    }

    /**
     * 从存活候选里挑一个「最内部」的方块：按六邻接为冰类方块的个数打分，
     * 取分数最高的一组（被冰包裹得最深，表面方块得分低），同分时用确定性哈希选一个。
     */
    private static BlockPos pickInterior(WorldGenLevel level, List<BlockPos> alive, long seed, BlockPos origin) {
        int bestScore = -1;
        List<BlockPos> best = new ArrayList<>();
        for (BlockPos pos : alive) {
            int score = 0;
            for (Direction dir : Direction.values()) {
                if (isHostIce(level.getBlockState(pos.relative(dir)))) {
                    score++;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best.clear();
                best.add(pos);
            } else if (score == bestScore) {
                best.add(pos);
            }
        }
        if (best.size() == 1) {
            return best.get(0);
        }
        long h = mix(seed ^ (origin.asLong() * 0x9E3779B97F4A7C15L) ^ 0x5DEECE66DL);
        return best.get((int) Math.floorMod(h, (long) best.size()));
    }

    /** 确定性掷骰：SplitMix64 混合世界种子与结构原点坐标，落在 [0, ONE_IN) 为 0 时命中 */
    public static boolean roll(long seed, BlockPos origin) {
        return Math.floorMod(mix(seed ^ (origin.asLong() * 0x9E3779B97F4A7C15L)), (long) ONE_IN) == 0L;
    }

    private static long mix(long h) {
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
