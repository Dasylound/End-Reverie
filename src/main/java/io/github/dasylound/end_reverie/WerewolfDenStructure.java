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

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
