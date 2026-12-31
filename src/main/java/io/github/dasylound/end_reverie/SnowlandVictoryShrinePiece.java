package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/**
 * 雪国胜利之剑神龛的单格结构片段：只负责在目标位置（冰原最高方块正上方那一格）
 * 放置神龛方块，由 {@link SnowlandVictoryShrineStructure} 选址。
 */
public class SnowlandVictoryShrinePiece extends StructurePiece {

    public static final StructurePieceType TYPE = (context, tag) -> new SnowlandVictoryShrinePiece(tag);

    private final BlockPos target;

    public SnowlandVictoryShrinePiece(BlockPos target) {
        super(TYPE, 0, new BoundingBox(target));
        this.target = target;
    }

    public SnowlandVictoryShrinePiece(CompoundTag tag) {
        super(TYPE, tag);
        this.target = new BlockPos(
            tag.getIntOr("SX", 0),
            tag.getIntOr("SY", 0),
            tag.getIntOr("SZ", 0)
        );
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("SX", this.target.getX());
        tag.putInt("SY", this.target.getY());
        tag.putInt("SZ", this.target.getZ());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pos) {
        if (!chunkBox.isInside(this.target)) {
            return;
        }
        if (this.target.getY() <= level.getMinY() + 1 || this.target.getY() >= level.getMaxY() - 1) {
            return;
        }
        BlockState state = EndReverie.SNOWLAND_VICTORY_SWORD_SHRINE.get().defaultBlockState();
        level.setBlock(this.target, state, 2);
        EndReverie.logInfo("[End-Reverie] 雪国胜利之剑神龛生成于 (" + this.target.getX() + ", "
            + this.target.getY() + ", " + this.target.getZ() + ")");
    }
}
