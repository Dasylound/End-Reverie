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
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

import java.util.List;

/**
 * 末地庄园方块片段：按相对区块放置由 {@link EndManorLayout} 依地形算好的方块。
 * 高度图 gzip 字节随结构 NBT 持久化，重启载入世界后仍按同一地形复现，不依赖内存缓存。
 */
public class EndManorPiece extends StructurePiece {
    private final BlockPos origin;
    private final byte[] heightMap;

    public EndManorPiece(BlockPos origin, byte[] heightMap) {
        super(EndReverie.END_MANOR_PIECE.get(), 0, new BoundingBox(
            origin.getX() - 128, -60, origin.getZ() - 128,
            origin.getX() + 128, 316, origin.getZ() + 128));
        this.origin = origin;
        this.heightMap = heightMap;
    }

    public EndManorPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(EndReverie.END_MANOR_PIECE.get(), tag);
        this.origin = new BlockPos(tag.getIntOr("X", 0), 0, tag.getIntOr("Z", 0));
        this.heightMap = tag.getByteArray("H").orElse(new byte[0]);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("X", origin.getX());
        tag.putInt("Z", origin.getZ());
        tag.putByteArray("H", heightMap);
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
        if (heightMap.length == 0) return;

        List<EndManorLayout.Entry> blocks =
            EndManorLayout.getOrBuild(origin.getX(), origin.getZ(), heightMap, level.getSeed())
                .getOrDefault(EndManorLayout.chunkKey(relX, relZ), List.of());
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (EndManorLayout.Entry e : blocks) {
            cursor.set(origin.getX() + e.x(), e.y(), origin.getZ() + e.z());
            if (!chunkBox.isInside(cursor)) continue;
            BlockState state = e.state();
            level.setBlock(cursor, state, 2);
            if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL)) {
                RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(),
                    BuiltInLootTables.END_CITY_TREASURE);
            }
        }
    }
}
