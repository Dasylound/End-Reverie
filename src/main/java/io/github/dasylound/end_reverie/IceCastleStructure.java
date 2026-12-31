package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * 「冰雪城堡」自定义结构：生成在主世界冰原（minecraft:snowy_plains），按 80% 概率随机出现，
 * 且每片 512×512 大区最多一座（并非每片冰原都有）。
 * 不再要求地形本身平坦：生成前采样整个 89×114 占地的地表高度，取最低点作为基准，
 * 高于最低点的坡地在生成时直接削平（见 {@link IceCastlePiece}），地基固定落在最低点上方 2 格以内。
 * 尺寸 89×96×114：主宫殿加高并配巨大蓝冰穹顶与四角圆塔，左右两侧各接一座带门廊冰穹的分支小宫殿，
 * 前半部是横跨冰湖的长拱桥，正对主宫殿正门。
 */
public class IceCastleStructure extends Structure {

    public static final int SIZE_X = 89;
    public static final int SIZE_Y = 96;
    public static final int SIZE_Z = 114;
    /** 模板中台基顶面所在层（模板 y=3） */
    public static final int FOUNDATION_TOP = 3;
    /** 模板中地基最底层所在层（模板 y=2，浮冰） */
    public static final int FOUNDATION_BOTTOM = 2;
    /**
     * 削平后的地面顶层所在模板层（相对模板原点的偏移）：origin.y + 1。
     * 地基只保留模板 y=2（浮冰）与 y=3（装饰冰面台基）两层，地面统一削平到地基底面下一层；
     * 基准取占地内最低地表，因此地基在最低处也最多只露出 2 格高，坡地高于最低点的部分直接削掉。
     */
    public static final int FLAT_GROUND_Y = FOUNDATION_BOTTOM - 1;
    private static final int MIN_SURFACE_Y = 60;
    /**
     * 候选位置真正生成冰雪城堡的概率。配合 structure_set 中 spacing=32（512×512 格一个候选区），
     * 每个大区最多只会生成一座城堡，且 80% 的命中冰原大区会有城堡，不会出现整张地图都找不到的情况。
     */
    private static final float SPAWN_CHANCE = 0.80F;
    /**
     * 采样占地最低地表时使用的相对坐标（相对候选中心，格）：中心 + 四角 + 四边中点，共 9 点。
     * getBaseHeight 每次都要做整列噪声计算、非常昂贵（/locate 也会反复调用本方法），
     * 因此绝不能整片密集采样，只取这 9 个关键点求最低值。
     */
    private static final int[][] HEIGHT_SAMPLES = {
        {0, 0},
        {-SIZE_X / 2, -SIZE_Z / 2}, {0, -SIZE_Z / 2}, {SIZE_X / 2, -SIZE_Z / 2},
        {-SIZE_X / 2, 0}, {SIZE_X / 2, 0},
        {-SIZE_X / 2, SIZE_Z / 2}, {0, SIZE_Z / 2}, {SIZE_X / 2, SIZE_Z / 2}
    };

    public static final MapCodec<IceCastleStructure> CODEC = Structure.simpleCodec(IceCastleStructure::new);
    public static final StructureType<IceCastleStructure> TYPE = () -> CODEC;

    public IceCastleStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // 按「世界种子 + 区块坐标」确定性掷骰：同一世界结果固定，80% 的冰原候选点生成城堡
        if (context.random().nextFloat() >= SPAWN_CHANCE) {
            return Optional.empty();
        }
        ChunkPos chunkPos = context.chunkPos();
        int x = chunkPos.getMiddleBlockX();
        int z = chunkPos.getMiddleBlockZ();
        Heightmap.Types heightmap = Heightmap.Types.WORLD_SURFACE_WG;
        // 采样占地关键点的地表高度，只取最低点作为基准（不拒绝起伏大的地形）
        int lowestY = Integer.MAX_VALUE;
        for (int[] offset : HEIGHT_SAMPLES) {
            int h = context.chunkGenerator().getBaseHeight(
                x + offset[0], z + offset[1], heightmap,
                context.heightAccessor(), context.randomState());
            if (h < lowestY) {
                lowestY = h;
            }
        }
        if (lowestY == Integer.MAX_VALUE || lowestY < MIN_SURFACE_Y) {
            return Optional.empty();
        }
        // 地基底面（模板 y=2）直接落在最低地表上方一格，地基顶面在最低点上方 2 格
        BlockPos stubPos = new BlockPos(x, lowestY, z);
        BlockPos origin = new BlockPos(
            x - SIZE_X / 2,
            lowestY - FOUNDATION_BOTTOM,
            z - SIZE_Z / 2);
        return Optional.of(new GenerationStub(stubPos, builder ->
            builder.addPiece(new IceCastlePiece(context.structureTemplateManager(), origin))));
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
