package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * 「末地庄园」世界结构：以原版末地城 + 模组扩建为中心，四座分散的末地村庄、
 * 草市、五处设施与天桥/隧道/地下通道由外圈道路连成一体。
 *
 * <p>生成点直接取结构集候选区块中心，不做噪声采样，保证 /locate 快速返回；
 * 平台抬高到 y=136（高于末地地形），避免地形穿插。
 */
public class EndManorStructure extends Structure {
    public static final MapCodec<EndManorStructure> CODEC = Structure.simpleCodec(EndManorStructure::new);
    public static final StructureType<EndManorStructure> TYPE = () -> CODEC;

    public EndManorStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos cp = context.chunkPos();
        // stub 用于 validBiome 与 /locate 展示；Piece 原点对齐到区块左上角，
        // 使相对区块索引与 EndManorData 的 (dx >> 4, dz >> 4) 严格一致
        BlockPos stub = new BlockPos(cp.getMinBlockX() + 8, EndManorData.BASE_Y, cp.getMinBlockZ() + 8);
        BlockPos origin = new BlockPos(cp.getMinBlockX(), EndManorData.BASE_Y, cp.getMinBlockZ());
        return Optional.of(new GenerationStub(stub,
            builder -> builder.addPiece(new EndManorPiece(origin))));
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
