package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import io.github.dasylound.end_reverie.CainGraveyardRegions.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 「该隐族城堡」自定义结构：由 {@link CainGraveyardRegions} 保证每一连通墓地片
 * 恰好有一座城堡，放在片内最高最平的山顶中心，并在放置前平整地基。
 *
 * 通过 data/end_reverie/worldgen/structure/cain_castle.json 与
 * data/end_reverie/worldgen/structure_set/cain_castle.json 数据驱动启用。
 */
public class CainCastleStructure extends Structure {

    public static final int SIZE_X = 72;
    public static final int SIZE_Y = 80;
    public static final int SIZE_Z = 134;

    /** 最低海拔门槛：比原先放宽，保证小片墓地也能选出山顶 */
    private static final int MIN_SURFACE_Y = 60;

    public static final MapCodec<CainCastleStructure> CODEC = Structure.simpleCodec(CainCastleStructure::new);
    public static final StructureType<CainCastleStructure> TYPE = () -> CODEC;

    public CainCastleStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        List<Component> components = CainGraveyardRegions.componentsForCandidate(context, context.chunkPos());
        if (components.isEmpty()) return Optional.empty();

        List<BlockPos> summits = new ArrayList<>();
        for (Component comp : components) {
            findSummit(context, comp).ifPresent(summits::add);
        }
        if (summits.isEmpty()) return Optional.empty();

        // Stub 位置用山顶中心，确保 isValidBiome 命中该隐墓地群系；
        // 模板原点让城堡水平中心与山顶对齐，台基顶面 (y=3) 与山顶齐平。
        List<BlockPos> places = summits;
        return Optional.of(new GenerationStub(summits.get(0), builder -> {
            for (BlockPos top : places) {
                BlockPos origin = new BlockPos(
                    top.getX() - SIZE_X / 2, top.getY() - 3, top.getZ() - SIZE_Z / 2);
                builder.addPiece(new CainCastlePiece(context.structureTemplateManager(), origin));
            }
        }));
    }

    /**
     * 纯噪声/高度图确定性计算某一墓地片内的最佳城堡山顶中心。
     * 供本结构与狼人巢穴选址共用：不依赖区块生成顺序，也不依赖 SavedData。
     */
    public static Optional<BlockPos> findSummit(GenerationContext context, Component comp) {
        int bestX = 0;
        int bestY = 0;
        int bestZ = 0;
        int bestScore = Integer.MIN_VALUE;
        boolean found = false;

        int[] packed = new int[comp.cellCount];
        final int[] idx = {0};
        comp.forEachCell(v -> packed[idx[0]++] = v);

        for (int p : packed) {
            int gcx = Component.unpackX(p);
            int gcz = Component.unpackZ(p);
            if (!CainGraveyardRegions.isGraveyardCell(context, gcx, gcz)) continue;
            int x = gcx * CainGraveyardRegions.CELL + CainGraveyardRegions.CELL / 2;
            int z = gcz * CainGraveyardRegions.CELL + CainGraveyardRegions.CELL / 2;
            int y = CainGraveyardRegions.surfaceY(context, x, z);
            if (y < MIN_SURFACE_Y) continue;
            Holder<Biome> biome = context.biomeSource().getNoiseBiome(
                QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
                context.randomState().sampler());
            if (!context.validBiome().test(biome)) continue;

            int rough = 0;
            for (int ox = -8; ox <= 8; ox += 8) {
                for (int oz = -8; oz <= 8; oz += 8) {
                    if (ox == 0 && oz == 0) continue;
                    rough += Math.abs(CainGraveyardRegions.surfaceY(context, x + ox, z + oz) - y);
                }
            }
            int score = y * 4 - rough;
            if (score > bestScore) {
                bestScore = score;
                bestX = x;
                bestY = y;
                bestZ = z;
                found = true;
            }
        }
        return found ? Optional.of(new BlockPos(bestX, bestY, bestZ)) : Optional.empty();
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
