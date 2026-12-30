package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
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
import net.minecraft.world.phys.AABB;

/**
 * 冰雪城堡（冰雪宫殿）模板方块：放置前清空 89×114 占地上的原地形与树木，
 * 从原地表向下垫满浮冰地基直到模板台基顶面（模板 y=3），
 * 再放置 data/end_reverie/structure/ice_castle.nbt。
 * 主宫殿王座前的高台上会生成一只「冰雪女皇」（见 {@link #QUEEN_OFFSET_X} 等常量）。
 */
public class IceCastlePiece extends TemplateStructurePiece {

    public static final Identifier TEMPLATE_ID = EndReverie.id("ice_castle");

    /**
     * 冰雪女皇在模板内的出生点（模板坐标）：主宫殿王座前的高台顶面中央。
     * 模板 y=12 为平滑石英台面（x 42..46, z 104..108），脚底站在 y=13；面朝正门/长桥（-Z 方向，yaw=180）。
     */
    public static final int QUEEN_OFFSET_X = 44;
    public static final int QUEEN_OFFSET_Y = 13;
    public static final int QUEEN_OFFSET_Z = 105;
    private static final float QUEEN_YAW = 180.0F;

    /**
     * 主宫殿照明已升级为全殿发光点阵（地面/天花发光冰砖、立柱冰灯、壁灯与 7 座巨型冰晶吊灯），
     * 见 {@link IcePalaceLighting}。
     */

    public static final StructurePieceType TYPE = new StructurePieceType.StructureTemplateType() {
        @Override
        public StructurePiece load(StructureTemplateManager manager, CompoundTag tag) {
            return new IceCastlePiece(manager, tag);
        }
    };

    private static StructurePlaceSettings makeSettings() {
        return new StructurePlaceSettings()
            .setRotation(Rotation.NONE)
            .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)
            .setIgnoreEntities(true);
    }

    public IceCastlePiece(StructureTemplateManager manager, BlockPos origin) {
        super(TYPE, 0, manager, TEMPLATE_ID, TEMPLATE_ID.toString(), makeSettings(), origin);
    }

    public IceCastlePiece(StructureTemplateManager manager, CompoundTag tag) {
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

        int x0 = Math.max(chunkBox.minX(), ox);
        int x1 = Math.min(chunkBox.maxX(), ox + IceCastleStructure.SIZE_X - 1);
        int z0 = Math.max(chunkBox.minZ(), oz);
        int z1 = Math.min(chunkBox.maxZ(), oz + IceCastleStructure.SIZE_Z - 1);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int foundationTop = oy + IceCastleStructure.FOUNDATION_TOP;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int groundY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                // 清空整座城堡与大桥占地内的原地形、树木、雪层
                for (int y = oy; y <= oy + IceCastleStructure.SIZE_Y - 1; y++) {
                    cursor.set(x, y, z);
                    if (!level.getBlockState(cursor).isAir()) {
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                // 垫实地基：从原地表（或模板底面）一直填到台基顶面，避免冰原起伏时悬空
                int from = Math.min(groundY + 1, oy);
                for (int y = from; y <= foundationTop; y++) {
                    cursor.set(x, y, z);
                    level.setBlock(cursor, Blocks.PACKED_ICE.defaultBlockState(), 2);
                }
            }
        }

        super.postProcess(level, structureManager, generator, random, chunkBox, chunkPos, pos);

        // 全殿照明：发光冰砖（地面/天花）、立柱冰灯、壁灯与 7 座巨型冰晶吊灯 + 锁链。
        // 这里用的是 WorldGenLevel（WorldGenRegion）读写当前区块包围盒内的方块，安全；
        // 不要改成对 ServerLevel 调用 getBlockState —— 那会在工作线程上等待自己正在生成的区块而卡死。
        IcePalaceLighting.placeDuringWorldGen(level, origin, chunkBox);

        // 空房间奖励箱：左右翼殿内室四角 + 正门两侧小侧室，箱内为 end_reverie:chests/ice_castle_reward 战利品表
        IceCastleLoot.placeDuringWorldGen(level, origin, chunkBox);

        // 冰雪女皇：只负责生成包含王座高台的那一个区块时放置，幂等且只放一只
        if (level.getLevel() instanceof ServerLevel server) {
            BlockPos queenPos = origin.offset(QUEEN_OFFSET_X, QUEEN_OFFSET_Y, QUEEN_OFFSET_Z);
            if (chunkBox.isInside(queenPos)) {
                spawnIceQueen(server, queenPos, origin);
            }
        }
    }

    /**
     * 在王座前高台生成一只冰雪女皇并绑定城堡范围（不能离开冰雪城堡）；
     * 附近 32 格已有女皇则跳过（幂等，避免多阶段重复生成）。
     */
    private static void spawnIceQueen(ServerLevel level, BlockPos pos, BlockPos castleOrigin) {
        if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            return;
        }
        AABB near = new AABB(pos).inflate(32.0D);
        if (!level.getEntitiesOfClass(IceQueenEntity.class, near, e -> true).isEmpty()) {
            return;
        }
        // 模板被改动时自下而上找一格可站立的空位。
        // 注意：postProcess 运行在区块生成工作线程上，此时目标区块尚未生成完成，
        // 绝不能调用 ServerLevel.getBlockState/getChunk —— 那会让工作线程阻塞等待「自己正在生成的区块」，直接死锁。
        // 因此不探测方块，直接使用模板约定的高台顶面坐标（模板 y=13 为平滑石英台面 y=12 上方的空气格），
        // 与 CainCastleEntities 一样只做不触碰区块数据的实体查询/添加。
        BlockPos stand = pos;
        IceQueenEntity queen = EndReverie.ICE_QUEEN.get().create(level, EntitySpawnReason.STRUCTURE);
        if (queen == null) {
            return;
        }
        queen.snapTo(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D, QUEEN_YAW, 0.0F);
        queen.setYBodyRot(QUEEN_YAW);
        queen.setYHeadRot(QUEEN_YAW);
        queen.setPersistenceRequired();
        // 绑定城堡包围盒：女皇只能在城堡内活动，追击时寻路目标也被钳制在城堡内
        queen.bindHome(castleOrigin);
        level.addFreshEntityWithPassengers(queen);
    }

    @Override
    protected void handleDataMarker(
        String metadata, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box
    ) {
        // 冰雪城堡没有 data marker
    }
}
