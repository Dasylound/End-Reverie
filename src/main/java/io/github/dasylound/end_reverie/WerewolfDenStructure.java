package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import io.github.dasylound.end_reverie.CainGraveyardRegions.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 「狼人巢穴」自定义结构：放在该隐墓地连通片最边缘的四端，每端一个，
 * 与同片城堡中心距 ≥100 格（100 格内绝不生成，且两建筑占地净空 ≥64 格），洞口朝 -Z（坡下），
 * 后部埋入山体；模板自带 4 只狼人（一组一个洞穴）。
 *
 * 与 cain_castle 共用 structure_set placement，但每端使用独立候选 start，
 * 且该候选不得被任何墓地片用作城堡 start，保证两者都完整落在各自的 ±8 区块传播范围内。
 */
public class WerewolfDenStructure extends Structure {

    public static final int SIZE_X = 20;
    public static final int SIZE_Y = 13;
    public static final int SIZE_Z = 15;

    /** 洞口前缘最低海拔，避免落到水边或深谷 */
    private static final int MIN_SURFACE_Y = 50;
    /** 洞口到后壁的合理高差范围（半坡）；模板洞底 15 格抬升 4 格，顶壳同步抬升 */
    private static final int MIN_SLOPE = 2;
    private static final int MAX_SLOPE = 8;
    private static final int IDEAL_SLOPE = 4;
    /**
     * 巢穴中心距负责候选 chunk 中心的最大偏移（格）。
     * /locate 返回的是 structure start 的 chunk 中心，而非 piece 实际位置，
     * 因此必须把洞厅紧贴 start（≤48 格），传送过去即可看到洞口。
     */
    private static final int MAX_OFFSET_FROM_START = 48;

    /** 巢穴占地与城堡占地之间至少留出的水平空隙（约 4 区块，保证视觉上不贴墙） */
    private static final int CASTLE_EDGE_BUFFER = 64;
    /** 巢穴距同片城堡中心的最小/最大距离：城堡 100 格内绝不生成 */
    private static final int MIN_CASTLE_DIST = 100;
    private static final int MAX_CASTLE_DIST = 1600;

    public static final MapCodec<WerewolfDenStructure> CODEC = Structure.simpleCodec(WerewolfDenStructure::new);
    public static final StructureType<WerewolfDenStructure> TYPE = () -> CODEC;

    public WerewolfDenStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        List<CainGraveyardRegions.DenTarget> targets =
            CainGraveyardRegions.denTargetsForCandidate(context, context.chunkPos());
        if (targets.isEmpty()) return Optional.empty();

        List<BlockPos> origins = new ArrayList<>();
        for (CainGraveyardRegions.DenTarget target : targets) {
            // 城堡位置必须由负责城堡的候选计算，与城堡结构实际选址完全一致
            Optional<BlockPos> castle = CainCastleStructure.findSummit(
                context, target.comp(), target.castleStart());
            if (castle.isEmpty()) continue;
            Optional<BlockPos> den = findDen(
                context, target.comp(), castle.get(), target.corner(), context.chunkPos());
            // 同一候选负责多个相邻片时，避免两个巢穴占地互相重叠
            if (den.isPresent()) {
                BlockPos p = den.get();
                boolean overlap = false;
                for (BlockPos prev : origins) {
                    if (Math.abs(prev.getX() - p.getX()) < SIZE_X + 16
                        && Math.abs(prev.getZ() - p.getZ()) < SIZE_Z + 16) {
                        overlap = true;
                        break;
                    }
                }
                if (!overlap) origins.add(p);
            }
        }
        if (origins.isEmpty()) return Optional.empty();

        for (BlockPos origin : origins) {
            EndReverie.logInfo("[End-Reverie] 狼人巢穴生成于 (" + origin.getX() + ", " + origin.getY()
                + ", " + origin.getZ() + ")，start=" + context.chunkPos());
        }

        BlockPos first = origins.get(0);
        int sx = first.getX() + SIZE_X / 2;
        int sz = first.getZ() + SIZE_Z / 2;
        // Stub 的 Y 必须取中心真实地表高度，与群系采样一致，确保 isValidBiome 命中墓地
        BlockPos stubPos = new BlockPos(sx, CainGraveyardRegions.surfaceY(context, sx, sz), sz);
        List<BlockPos> places = origins;
        return Optional.of(new GenerationStub(stubPos, builder -> {
            for (BlockPos origin : places) {
                builder.addPiece(new WerewolfDenPiece(context.structureTemplateManager(), origin));
            }
        }));
    }

    /** 在指定墓地片、靠近所属边缘端点且远离城堡的位置寻找最佳半坡洞口（紧贴负责候选 ±48 格） */
    private static Optional<BlockPos> findDen(
        GenerationContext context, Component comp, BlockPos castle, BlockPos corner, ChunkPos start
    ) {
        int centerX = start.getMiddleBlockX();
        int centerZ = start.getMiddleBlockZ();

        // 100 格中心距 / 64 格净空是硬约束；只放宽坡度，绝不向城堡靠近
        for (int pass = 0; pass < 2; pass++) {
            int minSlope = pass == 0 ? MIN_SLOPE : 0;
            int maxSlope = pass == 0 ? MAX_SLOPE : 32;
            int bestScore = Integer.MIN_VALUE;
            int bestX = 0, bestZ = 0, bestFrontY = 0;
            boolean found = false;

            for (int dx = -MAX_OFFSET_FROM_START; dx <= MAX_OFFSET_FROM_START; dx += 8) {
                for (int dz = -MAX_OFFSET_FROM_START; dz <= MAX_OFFSET_FROM_START; dz += 8) {
                    int cx = centerX + dx;
                    int cz = centerZ + dz;
                    int frontY = frontSurfaceY(context, comp, castle, cx, cz, minSlope, maxSlope);
                    if (frontY < 0) continue;

                    int backY = CainGraveyardRegions.surfaceY(context, cx, cz + SIZE_Z / 2);
                    int slope = backY - frontY;
                    int cornerDist = (int) Math.hypot(cx - corner.getX(), cz - corner.getZ());
                    int score = 40 - Math.abs(slope - IDEAL_SLOPE) * 2 + frontY / 8 - cornerDist / 8;
                    if (score > bestScore) {
                        bestScore = score;
                        bestX = cx;
                        bestZ = cz;
                        bestFrontY = frontY;
                        found = true;
                    }
                }
            }
            if (found) {
                // 模板洞底 y=1 对齐洞口前缘地表 bestFrontY，后部随坡埋入山体
                return Optional.of(new BlockPos(
                    bestX - SIZE_X / 2, bestFrontY - 1, bestZ - SIZE_Z / 2));
            }
        }
        return Optional.empty();
    }

    /** 供候选筛选复用：start 附近是否存在合法半坡洞口位置，避免选中无法生成巢穴的候选 */
    public static boolean hasValidDenSite(
        GenerationContext context, Component comp, BlockPos castle, ChunkPos start
    ) {
        int centerX = start.getMiddleBlockX();
        int centerZ = start.getMiddleBlockZ();
        for (int dx = -MAX_OFFSET_FROM_START; dx <= MAX_OFFSET_FROM_START; dx += 16) {
            for (int dz = -MAX_OFFSET_FROM_START; dz <= MAX_OFFSET_FROM_START; dz += 16) {
                if (frontSurfaceY(context, comp, castle, centerX + dx, centerZ + dz, 0, 32) >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 校验洞厅中心 (cx,cz) 是否合法，返回洞口前缘地表高度；不合法返回 -1 */
    private static int frontSurfaceY(
        GenerationContext context, Component comp, BlockPos castle,
        int cx, int cz, int minSlope, int maxSlope
    ) {
        if (!comp.containsCell(Math.floorDiv(cx, CainGraveyardRegions.CELL),
            Math.floorDiv(cz, CainGraveyardRegions.CELL))) return -1;

        double dist = Math.hypot(cx - castle.getX(), cz - castle.getZ());
        if (dist < MIN_CASTLE_DIST || dist > MAX_CASTLE_DIST) return -1;
        if (tooCloseToCastle(castle, cx, cz, MIN_CASTLE_DIST, CASTLE_EDGE_BUFFER)) return -1;

        int frontZ = cz - SIZE_Z / 2;
        int backZ = cz + SIZE_Z / 2;
        int frontY = CainGraveyardRegions.surfaceY(context, cx, frontZ);
        int backY = CainGraveyardRegions.surfaceY(context, cx, backZ);
        if (frontY < MIN_SURFACE_Y || backY >= context.heightAccessor().getMaxY() - SIZE_Y - 2) return -1;

        int slope = backY - frontY;
        if (slope < minSlope || slope > maxSlope) return -1;
        // 阶梯状山坡前后 7 格容易跨出墓地群系边界，只要求洞厅中心位于该隐墓地
        if (!isGraveyard(context, cx, frontY, cz)) return -1;
        return frontY;
    }

    private static boolean isGraveyard(GenerationContext context, int x, int y, int z) {
        Holder<Biome> biome = context.biomeSource().getNoiseBiome(
            QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
            context.randomState().sampler());
        return context.validBiome().test(biome);
    }

    /** 供模板放置阶段兜底：只检查同片城堡，避免误杀跨片的合法巢穴 */
    public static boolean isNearCastle(ServerLevel level, int x, int z) {
        var cache = level.getChunkSource();
        var gen = cache.getGenerator();
        GenerationContext ctx = new GenerationContext(
            level.registryAccess(), gen, gen.getBiomeSource(), cache.randomState(), null,
            level.getSeed(), new ChunkPos(x >> 4, z >> 4), level,
            biome -> biome.is(CainGraveyard.BIOME_KEY));
        return CainGraveyardRegions.componentAt(ctx, x, z)
            .flatMap(comp -> CainCastleStructure.findSummit(ctx, comp,
                CainGraveyardRegions.responsibleCandidate(ctx, comp.minCellX, comp.minCellZ)))
            .map(summit -> tooCloseToCastle(summit, x, z, MIN_CASTLE_DIST, CASTLE_EDGE_BUFFER))
            .orElse(false);
    }

    private static boolean tooCloseToCastle(
        BlockPos summit, int x, int z, int minDist, int edgeBuffer
    ) {
        double centerDist = Math.hypot(x - summit.getX(), z - summit.getZ());
        if (centerDist < minDist) return true;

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
        return Math.hypot(gapX, gapZ) < edgeBuffer;
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
