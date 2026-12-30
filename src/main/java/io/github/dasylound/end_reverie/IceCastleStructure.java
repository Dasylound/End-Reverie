package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * 「冰雪城堡」自定义结构：生成在主世界冰原（minecraft:snowy_plains），按 80% 概率随机出现，且每片 512×512 大区最多一座（并非每片冰原都有）。
 * 尺寸 89×96×114：主宫殿加高并配巨大蓝冰穹顶与四角圆塔，左右两侧各接一座带门廊冰穹的分支小宫殿，
 * 前半部是横跨冰湖的长拱桥，正对主宫殿正门。模板原点让台基顶面（模板 y=3）与地表齐平。
 */
public class IceCastleStructure extends Structure {

    public static final int SIZE_X = 89;
    public static final int SIZE_Y = 96;
    public static final int SIZE_Z = 114;
    /** 模板中台基顶面所在层（放置时与地表高度对齐） */
    public static final int FOUNDATION_TOP = 3;
    private static final int MIN_SURFACE_Y = 60;
    /**
     * 候选位置真正生成冰雪城堡的概率。配合 structure_set 中 spacing=32（512×512 格一个候选区），
     * 每个大区最多只会生成一座城堡，且 80% 的命中冰原大区会有城堡，不会出现整张地图都找不到的情况。
     */
    private static final float SPAWN_CHANCE = 0.80F;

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
        int surfaceY = context.chunkGenerator().getBaseHeight(
            x, z, Heightmap.Types.WORLD_SURFACE_WG,
            context.heightAccessor(), context.randomState());
        if (surfaceY < MIN_SURFACE_Y) {
            return Optional.empty();
        }
        BlockPos stubPos = new BlockPos(x, surfaceY, z);
        BlockPos origin = new BlockPos(
            x - SIZE_X / 2,
            surfaceY - FOUNDATION_TOP,
            z - SIZE_Z / 2);
        return Optional.of(new GenerationStub(stubPos, builder ->
            builder.addPiece(new IceCastlePiece(context.structureTemplateManager(), origin))));
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
