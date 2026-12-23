package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * 「该隐族城堡」自定义结构：在候选区块附近扫描该隐墓地群系的山顶最高点，
 * 将 72×80×134 的哥特城堡台基嵌入山顶（中心对准最高点），并在放置前平整地基。
 *
 * 通过 data/end_reverie/worldgen/structure/cain_castle.json 与
 * data/end_reverie/worldgen/structure_set/cain_castle.json 数据驱动启用。
 */
public class CainCastleStructure extends Structure {

    public static final int SIZE_X = 72;
    public static final int SIZE_Y = 80;
    public static final int SIZE_Z = 134;

    /** 在候选区块中心周围 ±96 格内寻找山顶 */
    private static final int SEARCH_RADIUS = 96;
    /** 采样步长（格） */
    private static final int SAMPLE_STEP = 8;
    /** 最低海拔门槛，避免城堡落到山脚或平地 */
    private static final int MIN_SURFACE_Y = 90;

    public static final MapCodec<CainCastleStructure> CODEC = Structure.simpleCodec(CainCastleStructure::new);
    public static final StructureType<CainCastleStructure> TYPE = () -> CODEC;

    public CainCastleStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int centerX = context.chunkPos().getMiddleBlockX();
        int centerZ = context.chunkPos().getMiddleBlockZ();
        int minY = context.heightAccessor().getMinY() + 1;

        int bestX = 0;
        int bestY = minY;
        int bestZ = 0;
        int bestScore = Integer.MIN_VALUE;
        boolean found = false;

        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx += SAMPLE_STEP) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz += SAMPLE_STEP) {
                int x = centerX + dx;
                int z = centerZ + dz;
                int y = context.chunkGenerator().getBaseHeight(
                    x, z, Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState()
                );
                if (y < MIN_SURFACE_Y) {
                    continue;
                }
                // 与原版 isValidBiome 一致，用该点实际高度转 quartY 采样群系
                Holder<Biome> biome = context.biomeSource().getNoiseBiome(
                    QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
                    context.randomState().sampler()
                );
                if (!context.validBiome().test(biome)) {
                    continue;
                }
                // 四邻高度差作为粗糙度：优先又高又平的山顶
                int rough = 0;
                rough += Math.abs(context.chunkGenerator().getBaseHeight(
                    x + 16, z, Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState()) - y);
                rough += Math.abs(context.chunkGenerator().getBaseHeight(
                    x - 16, z, Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState()) - y);
                rough += Math.abs(context.chunkGenerator().getBaseHeight(
                    x, z + 16, Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState()) - y);
                rough += Math.abs(context.chunkGenerator().getBaseHeight(
                    x, z - 16, Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState()) - y);

                int dist = Math.max(Math.abs(dx), Math.abs(dz));
                int score = y * 4 - rough - dist / 4;
                if (score > bestScore) {
                    bestScore = score;
                    bestX = x;
                    bestY = y;
                    bestZ = z;
                    found = true;
                }
            }
        }

        if (!found) {
            return Optional.empty();
        }

        // Stub 位置用山顶中心，确保 isValidBiome 命中该隐墓地群系；
        // 模板原点让城堡水平中心与山顶对齐，台基顶面 (y=3) 与山顶齐平。
        BlockPos summit = new BlockPos(bestX, bestY, bestZ);
        BlockPos origin = new BlockPos(bestX - SIZE_X / 2, bestY - 3, bestZ - SIZE_Z / 2);
        return Optional.of(new GenerationStub(summit, builder ->
            builder.addPiece(new CainCastlePiece(context.structureTemplateManager(), origin))
        ));
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
