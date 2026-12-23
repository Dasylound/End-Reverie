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

    /** 粗筛群系：候选区块中心 ±64 格，步长 32（仅 25 次采样） */
    private static final int COARSE_RADIUS = 64;
    private static final int COARSE_STEP = 32;
    /** 命中墓地群系后的局部精扫：±8 格，步长 8（3×3） */
    private static final int FINE_RADIUS = 8;
    private static final int FINE_STEP = 8;
    /** 最低海拔门槛，避免城堡落到山脚或平地 */
    private static final int MIN_SURFACE_Y = 90;

    public static final MapCodec<CainCastleStructure> CODEC = Structure.simpleCodec(CainCastleStructure::new);
    public static final StructureType<CainCastleStructure> TYPE = () -> CODEC;

    public CainCastleStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        Optional<BlockPos> summit = findSummit(context);
        if (summit.isEmpty()) return Optional.empty();

        BlockPos top = summit.get();
        // Stub 位置用山顶中心，确保 isValidBiome 命中该隐墓地群系；
        // 模板原点让城堡水平中心与山顶对齐，台基顶面 (y=3) 与山顶齐平。
        BlockPos origin = new BlockPos(top.getX() - SIZE_X / 2, top.getY() - 3, top.getZ() - SIZE_Z / 2);
        return Optional.of(new GenerationStub(top, builder ->
            builder.addPiece(new CainCastlePiece(context.structureTemplateManager(), origin))
        ));
    }

    /**
     * 纯噪声/高度图确定性计算候选 chunk 附近的最佳城堡山顶中心。
     * 供本结构与狼人巢穴选址共用：不依赖区块生成顺序，也不依赖 SavedData。
     */
    public static Optional<BlockPos> findSummit(GenerationContext context) {
        int centerX = context.chunkPos().getMiddleBlockX();
        int centerZ = context.chunkPos().getMiddleBlockZ();
        int minY = context.heightAccessor().getMinY() + 1;

        int bestX = 0;
        int bestY = minY;
        int bestZ = 0;
        int bestScore = Integer.MIN_VALUE;
        boolean found = false;

        // 第一层：32 格步长粗筛群系。绝大多数候选区块根本不在该隐墓地，
        // 不进入精细扫描，避免 /locate 对上千个候选做几十万次高度采样而卡死主线程。
        for (int dx = -COARSE_RADIUS; dx <= COARSE_RADIUS; dx += COARSE_STEP) {
            for (int dz = -COARSE_RADIUS; dz <= COARSE_RADIUS; dz += COARSE_STEP) {
                int cx = centerX + dx;
                int cz = centerZ + dz;
                int cy = context.chunkGenerator().getBaseHeight(
                    cx, cz, Heightmap.Types.WORLD_SURFACE_WG,
                    context.heightAccessor(), context.randomState()
                );
                // 与原版 isValidBiome 一致，用该点实际高度转 quartY 采样群系
                Holder<Biome> coarseBiome = context.biomeSource().getNoiseBiome(
                    QuartPos.fromBlock(cx), QuartPos.fromBlock(cy), QuartPos.fromBlock(cz),
                    context.randomState().sampler()
                );
                if (!context.validBiome().test(coarseBiome)) {
                    continue;
                }
                // 第二层：仅在命中墓地群系的点附近做 3×3 局部精扫，取高而平的山顶
                for (int fx = -FINE_RADIUS; fx <= FINE_RADIUS; fx += FINE_STEP) {
                    for (int fz = -FINE_RADIUS; fz <= FINE_RADIUS; fz += FINE_STEP) {
                        int x = cx + fx;
                        int z = cz + fz;
                        int y = context.chunkGenerator().getBaseHeight(
                            x, z, Heightmap.Types.WORLD_SURFACE_WG,
                            context.heightAccessor(), context.randomState()
                        );
                        if (y < MIN_SURFACE_Y) {
                            continue;
                        }
                        Holder<Biome> biome = context.biomeSource().getNoiseBiome(
                            QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
                            context.randomState().sampler()
                        );
                        if (!context.validBiome().test(biome)) {
                            continue;
                        }
                        int rough = 0;
                        for (int ox = -FINE_STEP; ox <= FINE_STEP; ox += FINE_STEP) {
                            for (int oz = -FINE_STEP; oz <= FINE_STEP; oz += FINE_STEP) {
                                if (ox == 0 && oz == 0) continue;
                                rough += Math.abs(context.chunkGenerator().getBaseHeight(
                                    x + ox, z + oz, Heightmap.Types.WORLD_SURFACE_WG,
                                    context.heightAccessor(), context.randomState()) - y);
                            }
                        }

                        int dist = Math.max(Math.abs(dx + fx), Math.abs(dz + fz));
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
            }
        }

        return found ? Optional.of(new BlockPos(bestX, bestY, bestZ)) : Optional.empty();
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
