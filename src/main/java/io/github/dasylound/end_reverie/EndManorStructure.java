package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * 「末地庄园」世界结构：直接嵌入末地地形，围绕自然生成的末地城外围展开，
 * 四座村庄、城头城尾草市、五处设施与全连通路网均依地形高低落地，不铺任何超平坦地基。
 *
 * <p>与 <code>minecraft:end_cities</code> 共用同一套 random_spread 候选网格
 * （spacing 20 / separation 11 / salt 10387313 / triangular），因此每一座入选庄园
 * 恰好出现在自然末地城所在的区块；再通过确定性稀疏筛选避免庄园彼此重叠。
 * 候选区块即生成点且不做额外噪声采样，<code>/locate structure end_reverie:end_manor</code> 可快速检索。
 */
public class EndManorStructure extends Structure {
    public static final MapCodec<EndManorStructure> CODEC = Structure.simpleCodec(EndManorStructure::new);
    public static final StructureType<EndManorStructure> TYPE = () -> CODEC;

    /** 与结构集 random_spread 的 spacing 一致（末地庄园/灯塔共用同一候选网格） */
    public static final int SPACING = 20;
    /** 候选区至少要有这么多比例的非虚空地形才生成庄园 */
    public static final float MIN_LAND = 0.18f;

    public EndManorStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos cp = context.chunkPos();
        int rx = Math.floorDiv(cp.x, SPACING);
        int rz = Math.floorDiv(cp.z, SPACING);
        if (!selected(rx, rz, context.seed())) return Optional.empty();

        int ax = cp.getMinBlockX();
        int az = cp.getMinBlockZ();
        byte[] heightMap = EndManorLayout.sampleHeight(ax, az,
            context.chunkGenerator(), context.randomState(), context.heightAccessor());
        // 全是虚空的候选点不生成
        if (EndManorLayout.landRatio(heightMap) < MIN_LAND) return Optional.empty();

        // 庄园数据/布局出错时只跳过本次生成，绝不让异常冒泡到区块生成线程拖垮整个世界
        try {
            EndManorLayout.getOrBuild(ax, az, heightMap, context.seed());
        } catch (RuntimeException e) {
            EndReverie.logInfo("[EndManor] 生成点计算失败，跳过该庄园：" + e);
            return Optional.empty();
        }
        BlockPos origin = new BlockPos(ax, 0, az);
        BlockPos stub = new BlockPos(ax + 8, 80, az + 8);
        return Optional.of(new GenerationStub(stub,
            builder -> builder.addPiece(new EndManorPiece(origin, heightMap))));
    }

    /** 每 3×3 候选区（60×60 区块）固定选 1 座庄园：约 1/9 的末地城带庄园，且至少相隔 40 区块不重叠 */
    static boolean selected(int rx, int rz, long seed) {
        int bx = Math.floorDiv(rx, 3), bz = Math.floorDiv(rz, 3);
        int ox = Math.floorMod(rx, 3), oz = Math.floorMod(rz, 3);
        long h = ((long) bx * 73856093L) ^ ((long) bz * 19349663L) ^ (seed * 83492791L);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return ox + oz * 3 == (int) Math.floorMod(h, 9L);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
