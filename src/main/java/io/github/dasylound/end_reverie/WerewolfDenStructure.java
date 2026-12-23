package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「狼人巢穴」自定义结构：仅生成于该隐墓地群系的半坡地带，
 * 洞口朝 -Z（坡下），后部埋入山体；模板自带 4 只狼人（一组一个洞穴）。
 *
 * 由 data/end_reverie/worldgen/structure/werewolf_den.json 与
 * structure_set/werewolf_den.json 数据驱动启用。
 */
public class WerewolfDenStructure extends Structure {

    public static final int SIZE_X = 20;
    public static final int SIZE_Y = 13;
    public static final int SIZE_Z = 15;

    /** 粗筛候选偏移与步长，避免 /locate 采样过重 */
    private static final int SEARCH_RADIUS = 24;
    private static final int SEARCH_STEP = 12;
    /** 洞口前缘最低海拔，避免落到水边或深谷 */
    private static final int MIN_SURFACE_Y = 50;
    /** 洞口到后壁的合理高差范围（半坡） */
    private static final int MIN_SLOPE = 2;
    private static final int MAX_SLOPE = 14;
    private static final int IDEAL_SLOPE = 6;

    /** 巢穴占地与城堡占地之间至少留出的水平空隙 */
    private static final int CASTLE_EDGE_BUFFER = 40;
    /** 城堡选址 region 缓存：key = seed + ":" + regionX + ":" + regionZ */
    private static final Map<String, Optional<BlockPos>> CASTLE_SUMMIT_CACHE = new ConcurrentHashMap<>();

    public static final MapCodec<WerewolfDenStructure> CODEC = Structure.simpleCodec(WerewolfDenStructure::new);
    public static final StructureType<WerewolfDenStructure> TYPE = () -> CODEC;

    public WerewolfDenStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int centerX = context.chunkPos().getMiddleBlockX();
        int centerZ = context.chunkPos().getMiddleBlockZ();
        var heightAccessor = context.heightAccessor();
        var randomState = context.randomState();

        int bestX = 0;
        int bestZ = 0;
        int bestFrontY = 0;
        int bestScore = Integer.MIN_VALUE;
        boolean found = false;

        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx += SEARCH_STEP) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz += SEARCH_STEP) {
                int cx = centerX + dx;
                int cz = centerZ + dz;
                int cy = context.chunkGenerator().getBaseHeight(
                    cx, cz, Heightmap.Types.WORLD_SURFACE_WG, heightAccessor, randomState);
                if (!isGraveyard(context, cx, cy, cz)) continue;
                // 选址阶段就用纯噪声确定性排除城堡区域，不依赖区块生成顺序或 SavedData
                if (isNearCastle(context, cx, cz)) continue;

                int frontZ = cz - SIZE_Z / 2;
                int backZ = cz + SIZE_Z / 2;
                int frontY = context.chunkGenerator().getBaseHeight(
                    cx, frontZ, Heightmap.Types.WORLD_SURFACE_WG, heightAccessor, randomState);
                int backY = context.chunkGenerator().getBaseHeight(
                    cx, backZ, Heightmap.Types.WORLD_SURFACE_WG, heightAccessor, randomState);
                if (frontY < MIN_SURFACE_Y || backY >= heightAccessor.getMaxY() - SIZE_Y - 2) continue;

                int slope = backY - frontY;
                if (slope < MIN_SLOPE || slope > MAX_SLOPE) continue;
                if (!isGraveyard(context, cx, frontY, frontZ)
                    || !isGraveyard(context, cx, backY, backZ)) continue;

                int score = 40 - Math.abs(slope - IDEAL_SLOPE) * 3 + frontY / 8;
                if (score > bestScore) {
                    bestScore = score;
                    bestX = cx;
                    bestZ = cz;
                    bestFrontY = frontY;
                    found = true;
                }
            }
        }

        if (!found) return Optional.empty();

        // 模板洞底 y=1 对齐洞口前缘地表 bestFrontY，后部随坡埋入山体
        BlockPos origin = new BlockPos(
            bestX - SIZE_X / 2, bestFrontY - 1, bestZ - SIZE_Z / 2);
        return Optional.of(new GenerationStub(new BlockPos(bestX, bestFrontY, bestZ), builder ->
            builder.addPiece(new WerewolfDenPiece(context.structureTemplateManager(), origin))
        ));
    }

    private static boolean isGraveyard(GenerationContext context, int x, int y, int z) {
        Holder<Biome> biome = context.biomeSource().getNoiseBiome(
            QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
            context.randomState().sampler());
        return context.validBiome().test(biome);
    }

    /**
     * 不依赖生成顺序地判断 (x, z) 是否离某座该隐族城堡太近。
     * 复现 cain_castle 的 random_spread 候选 chunk，用纯噪声算出城堡山顶中心，
     * 再同时检查「中心距 ≥ 112」与「占地边缘间隔 ≥ 40」。
     */
    public static boolean isNearCastle(GenerationContext context, int x, int z) {
        RandomSpreadStructurePlacement placement = castlePlacement(context.registryAccess());
        int spacing = placement.spacing();
        int reach = WerewolfPopulation.CASTLE_MIN_DISTANCE
            + Math.max(CainCastleStructure.SIZE_X, CainCastleStructure.SIZE_Z) / 2;
        // getPotentialStructureChunk 内部会对传入坐标做 floorDiv(..., spacing)，
        // 因此这里必须传 chunk 坐标（按 spacing 步进），而不是 region 索引。
        int minChunkX = (x - reach) >> 4;
        int maxChunkX = (x + reach) >> 4;
        int minChunkZ = (z - reach) >> 4;
        int maxChunkZ = (z + reach) >> 4;

        for (int cx = Math.floorDiv(minChunkX, spacing) * spacing; cx <= maxChunkX; cx += spacing) {
            for (int cz = Math.floorDiv(minChunkZ, spacing) * spacing; cz <= maxChunkZ; cz += spacing) {
                ChunkPos potential = placement.getPotentialStructureChunk(context.seed(), cx, cz);
                Optional<BlockPos> summit = summitForChunk(context, potential);
                if (summit.isPresent() && tooCloseToCastle(summit.get(), x, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 供模板放置阶段做兜底：即使城堡 SavedData 尚未登记也能拦住 */
    public static boolean isNearCastle(ServerLevel level, int x, int z) {
        var cache = level.getChunkSource();
        var gen = cache.getGenerator();
        GenerationContext ctx = new GenerationContext(
            level.registryAccess(), gen, gen.getBiomeSource(), cache.randomState(), null,
            level.getSeed(), new ChunkPos(x >> 4, z >> 4), level,
            biome -> biome.is(CainGraveyard.BIOME_KEY));
        return isNearCastle(ctx, x, z);
    }

    private static Optional<BlockPos> summitForChunk(GenerationContext context, ChunkPos chunkPos) {
        String key = context.seed() + ":" + chunkPos.x + ":" + chunkPos.z;
        return CASTLE_SUMMIT_CACHE.computeIfAbsent(key, k -> {
            GenerationContext castleCtx = new GenerationContext(
                context.registryAccess(), context.chunkGenerator(), context.biomeSource(),
                context.randomState(), null, context.seed(), chunkPos,
                context.heightAccessor(), context.validBiome());
            return CainCastleStructure.findSummit(castleCtx);
        });
    }

    private static RandomSpreadStructurePlacement castlePlacement(RegistryAccess access) {
        var set = access.lookupOrThrow(Registries.STRUCTURE_SET).getOptional(EndReverie.id("cain_castle"));
        if (set.isPresent() && set.get().placement() instanceof RandomSpreadStructurePlacement p) {
            return p;
        }
        return new RandomSpreadStructurePlacement(32, 24, RandomSpreadType.LINEAR, 20261223);
    }

    private static boolean tooCloseToCastle(BlockPos summit, int x, int z) {
        double centerDist = Math.hypot(x - summit.getX(), z - summit.getZ());
        if (centerDist < WerewolfPopulation.CASTLE_MIN_DISTANCE) return true;

        int cMinX = summit.getX() - CainCastleStructure.SIZE_X / 2;
        int cMaxX = cMinX + CainCastleStructure.SIZE_X - 1;
        int cMinZ = summit.getZ() - CainCastleStructure.SIZE_Z / 2;
        int cMaxZ = cMinZ + CainCastleStructure.SIZE_Z - 1;
        int dMinX = x - SIZE_X / 2;
        int dMaxX = dMinX + SIZE_X - 1;
        int dMinZ = z - SIZE_Z / 2;
        int dMaxZ = dMinZ + SIZE_Z - 1;
        int gapX = Math.max(0, Math.max(cMinX - dMaxX, dMinX - cMaxX));
        int gapZ = Math.max(0, Math.max(cMinZ - dMaxZ, dMinZ - cMaxZ));
        return Math.hypot(gapX, gapZ) < CASTLE_EDGE_BUFFER;
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
