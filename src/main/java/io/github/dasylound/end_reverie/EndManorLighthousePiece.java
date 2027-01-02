package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * 「末地庄园灯塔」检索结构的占位片段：只记录灯塔占地范围，不放置任何方块
 * （灯塔本体照旧由 {@link EndManorPiece} 负责），作用是让该结构起始有效、可被 /locate 命中。
 */
public class EndManorLighthousePiece extends StructurePiece {
    public EndManorLighthousePiece(BoundingBox box) {
        super(EndReverie.END_MANOR_LIGHTHOUSE_PIECE.get(), 0, box);
    }

    public EndManorLighthousePiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(EndReverie.END_MANOR_LIGHTHOUSE_PIECE.get(), tag);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        // 只依赖基类保存的 BB（占地包围盒），无额外字段
    }

    @Override
    public void addChildren(StructurePiece piece, StructurePieceAccessor accessor, RandomSource random) {}

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pos) {
        // 纯检索标记，不放置方块
    }
}
