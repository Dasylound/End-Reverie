package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 「末地庄园灯塔」结构：并非独立建筑（灯塔本体仍由 {@link EndManorStructure} 的
 * {@link EndManorPiece} 照常放置），只提供一个可被 {@code /locate structure} 检索的条目
 * {@code end_reverie:end_manor_lighthouse}，定位坐标由 {@link EndManorLighthousePlacement}
 * 平移到灯塔模块中心。
 *
 * <p>它与庄园共用同一套 random_spread 候选区块，并且沿用完全相同的生成条件
 * （同一选中规则、陆地占比与布局可算），因此只对真正会生成的庄园产出结构起始；
 * 其余情况返回空，不会产生额外建筑，也不会拖慢或改变庄园本身的生成。
 */
public class EndManorLighthouseStructure extends Structure {
    public static final MapCodec<EndManorLighthouseStructure> CODEC =
        Structure.simpleCodec(EndManorLighthouseStructure::new);
    public static final StructureType<EndManorLighthouseStructure> TYPE = () -> CODEC;

    public EndManorLighthouseStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos cp = context.chunkPos();
        int rx = Math.floorDiv(cp.x, EndManorStructure.SPACING);
        int rz = Math.floorDiv(cp.z, EndManorStructure.SPACING);
        if (!EndManorStructure.selected(rx, rz, context.seed())) return Optional.empty();

        EndManorData.Module lighthouse = EndManorData.module("lighthouse");
        if (lighthouse == null) return Optional.empty();

        int ax = cp.getMinBlockX();
        int az = cp.getMinBlockZ();

        // 与庄园完全一致的生成条件；布局若已算过就直接复用，避免重复采样 253×253 地形
        Map<Long, List<EndManorLayout.Entry>> layout = EndManorLayout.cached(ax, az, context.seed());
        if (layout == null) {
            byte[] heightMap = EndManorLayout.sampleHeight(ax, az,
                context.chunkGenerator(), context.randomState(), context.heightAccessor());
            if (EndManorLayout.landRatio(heightMap) < EndManorStructure.MIN_LAND) return Optional.empty();
            try {
                layout = EndManorLayout.getOrBuild(ax, az, heightMap, context.seed());
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }

        // 取灯塔模块占地范围内的实际落地方块，确定灯塔的地基与塔顶高度
        int halfW = lighthouse.w() / 2 + 1;
        int halfD = lighthouse.d() / 2 + 1;
        int relChunkX = Math.floorDiv(lighthouse.cx(), 16);
        int relChunkZ = Math.floorDiv(lighthouse.cz(), 16);
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int dcx = -1; dcx <= 1; dcx++) {
            for (int dcz = -1; dcz <= 1; dcz++) {
                List<EndManorLayout.Entry> blocks =
                    layout.get(EndManorLayout.chunkKey(relChunkX + dcx, relChunkZ + dcz));
                if (blocks == null) continue;
                for (EndManorLayout.Entry e : blocks) {
                    if (Math.abs(e.x() - lighthouse.cx()) > halfW || Math.abs(e.z() - lighthouse.cz()) > halfD) continue;
                    minY = Math.min(minY, e.y());
                    maxY = Math.max(maxY, e.y());
                }
            }
        }
        if (minY > maxY) return Optional.empty();

        BoundingBox box = new BoundingBox(
            ax + lighthouse.cx() - halfW, minY, az + lighthouse.cz() - halfD,
            ax + lighthouse.cx() + halfW, maxY, az + lighthouse.cz() + halfD);
        // 群系校验用的存根位置与庄园保持一致（同一候选区块内的固定点），保证两边同生同灭
        BlockPos stub = new BlockPos(ax + 8, 80, az + 8);
        return Optional.of(new GenerationStub(stub, builder -> builder.addPiece(new EndManorLighthousePiece(box))));
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
