package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

import java.util.List;

/**
 * 末地庄园的方块片段：逐区块按预分组数据放置真实方块（约 30 万格），
 * 覆盖四座村庄、草市、中心原版+模组扩建末地城、五处设施与三种路型。
 */
public class EndManorPiece extends StructurePiece {
    /** 相对中心的半径（格），与导出数据 ±126 对齐 */
    private static final int RADIUS = 127;
    /** 最高建筑为中心末地城塔顶（相对 y=83） */
    private static final int MAX_Y = 90;

    private final BlockPos origin;

    public EndManorPiece(BlockPos origin) {
        super(EndReverie.END_MANOR_PIECE.get(), 0, new BoundingBox(
            origin.getX() - RADIUS, origin.getY() - 4, origin.getZ() - RADIUS,
            origin.getX() + RADIUS, origin.getY() + MAX_Y, origin.getZ() + RADIUS));
        this.origin = origin;
    }

    public EndManorPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(EndReverie.END_MANOR_PIECE.get(), tag);
        this.origin = new BlockPos(
            tag.getInt("X").orElse(0), tag.getInt("Y").orElse(EndManorData.BASE_Y), tag.getInt("Z").orElse(0));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("X", origin.getX());
        tag.putInt("Y", origin.getY());
        tag.putInt("Z", origin.getZ());
    }

    @Override
    public void addChildren(StructurePiece piece, net.minecraft.world.level.levelgen.structure.StructurePieceAccessor accessor,
                            RandomSource random) {}

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pos) {
        int relX = chunkPos.x - (origin.getX() >> 4);
        int relZ = chunkPos.z - (origin.getZ() >> 4);
        if (Math.abs(relX) > EndManorData.CHUNK_RADIUS || Math.abs(relZ) > EndManorData.CHUNK_RADIUS) return;

        int baseX = chunkPos.getMinBlockX();
        int baseZ = chunkPos.getMinBlockZ();
        int baseY = origin.getY();
        List<EndManorData.Entry> blocks = EndManorData.chunkBlocks(relX, relZ);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (EndManorData.Entry e : blocks) {
            cursor.set(baseX + e.x(), baseY + e.y(), baseZ + e.z());
            if (!chunkBox.isInside(cursor)) continue;
            BlockState state = e.state();
            level.setBlock(cursor, state, 2);
            // 中心城与村庄里的普通容器挂末地城战利品表，实测可开箱
            if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL)) {
                RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(),
                    BuiltInLootTables.END_CITY_TREASURE);
            }
        }
    }
}
