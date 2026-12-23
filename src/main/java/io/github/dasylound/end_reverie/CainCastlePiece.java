package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * 该隐族城堡的模板方块：放置前按原地形削平山顶、垫实台基下方，
 * 再放置 data/end_reverie/structures/cain_castle.nbt（72×80×134）。
 */
public class CainCastlePiece extends TemplateStructurePiece {

    public static final Identifier TEMPLATE_ID = EndReverie.id("cain_castle");

    public static final StructurePieceType TYPE = new StructurePieceType.StructureTemplateType() {
        @Override
        public StructurePiece load(StructureTemplateManager manager, CompoundTag tag) {
            return new CainCastlePiece(manager, tag);
        }
    };

    private static StructurePlaceSettings makeSettings() {
        return new StructurePlaceSettings()
            .setRotation(Rotation.NONE)
            .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)
            .setIgnoreEntities(false);
    }

    public CainCastlePiece(StructureTemplateManager manager, BlockPos origin) {
        super(TYPE, 0, manager, TEMPLATE_ID, TEMPLATE_ID.toString(), makeSettings(), origin);
    }

    public CainCastlePiece(StructureTemplateManager manager, CompoundTag tag) {
        super(TYPE, tag, manager, id -> makeSettings());
    }

    @Override
    public void postProcess(
        WorldGenLevel level,
        StructureManager structureManager,
        ChunkGenerator generator,
        RandomSource random,
        BoundingBox chunkBox,
        ChunkPos chunkPos,
        BlockPos pos
    ) {
        BlockPos origin = this.templatePosition();
        // 每个该隐墓地群系只保留一座城堡：同片墓地已有城堡则整个跳过（不平整地形、不放实体）
        if (level.getLevel() instanceof ServerLevel serverLevel) {
            BlockPos center = new BlockPos(
                origin.getX() + CainCastleStructure.SIZE_X / 2,
                origin.getY(),
                origin.getZ() + CainCastleStructure.SIZE_Z / 2
            );
            if (!CainCastleRegistry.get(serverLevel).tryRegister(serverLevel, center)) {
                return;
            }
        }
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        // 仅处理当前区块与城堡占地 (72 × 134) 的交集，保证逐区块放置幂等
        int x0 = Math.max(chunkBox.minX(), ox);
        int x1 = Math.min(chunkBox.maxX(), ox + CainCastleStructure.SIZE_X - 1);
        int z0 = Math.max(chunkBox.minZ(), oz);
        int z1 = Math.min(chunkBox.maxZ(), oz + CainCastleStructure.SIZE_Z - 1);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int groundY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                // 无条件清空整个城堡模板体积内的原地形、树木与旧结构残留，
                // 不依赖 WORLD_SURFACE_WG（结构方块可能未计入高度图，导致清空不彻底）
                for (int y = oy; y <= oy + CainCastleStructure.SIZE_Y - 1; y++) {
                    cursor.set(x, y, z);
                    if (!level.getBlockState(cursor).isAir()) {
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                // 地形低于台基顶面（模板 y=3）的位置向下垫深板岩砖，避免悬空
                if (groundY < oy + 3) {
                    for (int y = groundY + 1; y <= oy + 3; y++) {
                        cursor.set(x, y, z);
                        level.setBlock(cursor, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
                    }
                }
            }
        }

        super.postProcess(level, structureManager, generator, random, chunkBox, chunkPos, pos);
    }

    @Override
    protected void handleDataMarker(
        String metadata, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box
    ) {
        // 城堡 NBT 中没有 data marker 方块
    }
}
