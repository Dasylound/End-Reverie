package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * 「雪国胜利之剑神龛」结构：只在陆地冰原群系（冰刺之地、积雪平原）里，
 * 找到候选点附近（水平 24 格内、逐级采样）海拔最高且高于海平面的冰原地表，
 * 把剑插在那格最高的地表方块之上。冻洋、深冻洋、冻河等海面群系不再参与选址，
 * 避免剑被插在海冰上、/locate 定位也落在海里。
 *
 * <p>采样只认本结构配置的冰原群系，因此「该冰原」在玩法上就是剑所在位置半径 96 格内的冰原荒原：
 * 剑与冰雕都在同一片冰原上，拔剑前必须清光这片冰原里的绝望冰雕。
 * 落点限制在候选区块中心 24 格内（structure_set 的 locate_offset 指向区块中心），
 * 用 /locate 定位后最多走 24 格就能看到高处插着的剑。
 */
public class SnowlandVictoryShrineStructure extends Structure {

    /** 以候选区块中心为圆心搜索最高点的半径（格） */
    private static final int SEARCH_RADIUS = 24;
    /** 粗扫步长（格），找到最高点后再在其 1 格邻域内细化 */
    private static final int COARSE_STEP = 2;

    public static final MapCodec<SnowlandVictoryShrineStructure> CODEC =
        Structure.simpleCodec(SnowlandVictoryShrineStructure::new);
    public static final StructureType<SnowlandVictoryShrineStructure> TYPE = () -> CODEC;

    public SnowlandVictoryShrineStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunkPos = context.chunkPos();
        int centerX = chunkPos.getMiddleBlockX();
        int centerZ = chunkPos.getMiddleBlockZ();

        int bestY = Integer.MIN_VALUE;
        int bestX = 0;
        int bestZ = 0;
        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx += COARSE_STEP) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz += COARSE_STEP) {
                if (dx * dx + dz * dz > SEARCH_RADIUS * SEARCH_RADIUS) {
                    continue;
                }
                int x = centerX + dx;
                int z = centerZ + dz;
                int y = surfaceY(context, x, z);
                if (y <= bestY || !isValidLandColumn(context, x, y, z)) {
                    continue;
                }
                bestY = y;
                bestX = x;
                bestZ = z;
            }
        }
        if (bestY == Integer.MIN_VALUE) {
            return Optional.empty();
        }

        // 粗扫最高点周围 1 格范围内逐格细化，确保落点就是这片冰原的最高地表
        int coarseX = bestX;
        int coarseZ = bestZ;
        for (int dx = -COARSE_STEP; dx <= COARSE_STEP; dx++) {
            for (int dz = -COARSE_STEP; dz <= COARSE_STEP; dz++) {
                int x = coarseX + dx;
                int z = coarseZ + dz;
                int y = surfaceY(context, x, z);
                if (y > bestY && isValidLandColumn(context, x, y, z)) {
                    bestY = y;
                    bestX = x;
                    bestZ = z;
                }
            }
        }

        // getBaseHeight 返回地表最高方块上方那一格空气的 y，剑就插在这一格
        BlockPos target = new BlockPos(bestX, bestY, bestZ);
        return Optional.of(new GenerationStub(target, builder ->
            builder.addPiece(new SnowlandVictoryShrinePiece(target))));
    }

    private static int surfaceY(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
            context.heightAccessor(), context.randomState());
    }

    /** 落点必须是高于海平面的陆地冰原（y 为地表上方空气格，故至少比海平面高 1 格）。 */
    private static boolean isValidLandColumn(GenerationContext context, int x, int y, int z) {
        if (y < context.chunkGenerator().getSeaLevel() + 1) {
            return false;
        }
        Holder<Biome> biome = context.biomeSource().getNoiseBiome(
            QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
            context.randomState().sampler());
        return context.validBiome().test(biome);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
