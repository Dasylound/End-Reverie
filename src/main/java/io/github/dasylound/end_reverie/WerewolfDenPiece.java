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
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        // 远离该隐族城堡：已登记城堡 + 纯噪声确定性选址双重检查，
        // 防止旧存档中已写入的巢穴 start 因城堡尚未登记而刷进城堡底下
        if (level.getLevel() instanceof ServerLevel serverLevel) {
            int cx = ox + WerewolfDenStructure.SIZE_X / 2;
            int cz = oz + WerewolfDenStructure.SIZE_Z / 2;
            if (CainCastleRegistry.distanceToNearestCastle(serverLevel, cx, cz)
                < WerewolfPopulation.CASTLE_MIN_DISTANCE
                || WerewolfDenStructure.isNearCastle(serverLevel, cx, cz)) {
                return;
            }
        }

        int x0 = Math.max(chunkBox.minX(), ox);
        int x1 = Math.min(chunkBox.maxX(), ox + WerewolfDenStructure.SIZE_X - 1);
        int z0 = Math.max(chunkBox.minZ(), oz);
        int z1 = Math.min(chunkBox.maxZ(), oz + WerewolfDenStructure.SIZE_Z - 1);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int lx = x - ox;
                int lz = z - oz;
                int groundY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                // 洞穴空间（模板内 x=2..17, z=0..12, y=2..10）先清掉原地形山石，
                // 防止半坡山体穿入洞内；随后 super.postProcess 用模板覆盖外壳与顶盖
                if (lx >= 2 && lx <= 17 && lz >= 0 && lz <= 12) {
                    int topY = Math.min(groundY, oy + 10);
                    for (int y = oy + 2; y <= topY; y++) {
                        cursor.set(x, y, z);
                        if (!level.getBlockState(cursor).isAir()) {
                            level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                        }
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
