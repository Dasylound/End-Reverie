package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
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
 * 狼人巢穴模板方块：放置前清空洞穴内部原地形、垫实坡下悬空处，
 * 再放置 data/end_reverie/structure/werewolf_den.nbt（20×13×15，自带 4 只狼人）。
 */
public class WerewolfDenPiece extends TemplateStructurePiece {

    public static final Identifier TEMPLATE_ID = EndReverie.id("werewolf_den");

    public static final StructurePieceType TYPE = new StructurePieceType.StructureTemplateType() {
        @Override
        public StructurePiece load(StructureTemplateManager manager, CompoundTag tag) {
            return new WerewolfDenPiece(manager, tag);
        }
    };

    private static StructurePlaceSettings makeSettings() {
        return new StructurePlaceSettings()
            .setRotation(Rotation.NONE)
            .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)
            .setIgnoreEntities(false);
    }

    public WerewolfDenPiece(StructureTemplateManager manager, BlockPos origin) {
        super(TYPE, 0, manager, TEMPLATE_ID, TEMPLATE_ID.toString(), makeSettings(), origin);
    }

    public WerewolfDenPiece(StructureTemplateManager manager, CompoundTag tag) {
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
        // 登记巢穴中心，供下级吸血鬼自然刷新避让
        if (level.getLevel() instanceof ServerLevel serverLevel) {
            BlockPos center = new BlockPos(
                origin.getX() + WerewolfDenStructure.SIZE_X / 2,
                origin.getY(),
                origin.getZ() + WerewolfDenStructure.SIZE_Z / 2
            );
            WerewolfDenRegistry.get(serverLevel).register(center);
        }
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        int x0 = Math.max(chunkBox.minX(), ox);
        int x1 = Math.min(chunkBox.maxX(), ox + WerewolfDenStructure.SIZE_X - 1);
        int z0 = Math.max(chunkBox.minZ(), oz);
        int z1 = Math.min(chunkBox.maxZ(), oz + WerewolfDenStructure.SIZE_Z - 1);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int groundY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                // 无条件清空整个巢穴模板体积内的原地形山石（不依赖高度图），
                // 防止半坡山体穿入洞厅或把顶壳深埋；随后 super.postProcess 放置模板
                for (int y = oy; y <= oy + WerewolfDenStructure.SIZE_Y - 1; y++) {
                    cursor.set(x, y, z);
                    if (!level.getBlockState(cursor).isAir()) {
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                // 坡下地形低于模板洞底（模板 y=1）时向下垫圆石/墓土，避免悬空
                if (groundY < oy + 1) {
                    for (int y = groundY + 1; y <= oy + 1; y++) {
                        cursor.set(x, y, z);
                        level.setBlock(cursor, ((x + z + y) % 3 == 0
                            ? EndReverie.CAIN_SOIL.get() : Blocks.COBBLESTONE).defaultBlockState(), 2);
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
        // 巢穴 NBT 中没有 data marker 方块
    }
}
