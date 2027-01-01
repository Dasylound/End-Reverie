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
 * 以占地内最低地表为基准把地面统一削平到地基底面下一层（高于基准的坡地全部削掉，基准以下的小洼地用浮冰填平），
 * 地基只保留 2 格高（模板 y=2 浮冰 + y=3 冰面台基），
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
     * 占地外坡面过渡带宽度（格）：把包围盒向外扩这么多，让占地四周的区块也执行 postProcess 做坡面收边。
     * 必须 ≤ 16（区块生成特征阶段对相邻区块的写入半径为 16 格），否则超出的修改会被丢弃。
     */
    private static final int BLEND_MARGIN = 12;
    /** 地表高出平坦线达到该值（格）的坡地按「悬崖」处理；低于该值的削成缓坡提前收坡 */
    private static final int CLIFF_MIN_HEIGHT = 7;
    /** 缓坡每下降 1 格需要的水平距离（格） */
    private static final int RAMP_RUN_PER_DROP = 2;
    /** 悬崖顶部做崎岖起伏造型的环宽（格，从占地边缘向外数） */
    private static final int CLIFF_EDGE_WIDTH = 2;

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
        // 扩大包围盒：让占地四周过渡带所在的区块也会回调 postProcess
        this.boundingBox = this.boundingBox.inflatedBy(BLEND_MARGIN, 0, BLEND_MARGIN);
    }

    public IceCastlePiece(StructureTemplateManager manager, CompoundTag tag) {
        super(TYPE, tag, manager, id -> makeSettings());
        this.boundingBox = this.boundingBox.inflatedBy(BLEND_MARGIN, 0, BLEND_MARGIN);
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
        // 地基只有两层：模板 y=2（浮冰）与 y=3（冰面台基）。origin.y 由结构按占地最低地表算出，
        // 因此平坦线（oy+1）就是最低地表顶层：高于它的坡地/树木/雪层全部削掉（即使高过结构顶也清空），
        // 基准以下的小洼地用浮冰填平，地基在任何位置都最多只露出 2 格高。
        int flatGroundY = oy + IceCastleStructure.FLAT_GROUND_Y;
        int clearTop = oy + IceCastleStructure.SIZE_Y - 1;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                // 削平坡地并为城堡/大桥让出空间：平坦线以上（含原地形、树木、雪层）全部清空
                int top = Math.max(clearTop, surfaceY);
                for (int y = flatGroundY + 1; y <= top; y++) {
                    cursor.set(x, y, z);
                    if (!level.getBlockState(cursor).isAir()) {
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                // 填平洼地：原地表低于平坦线时用浮冰补到平坦线（surfaceY 是原地表上方第一格空气）
                for (int y = surfaceY; y <= flatGroundY; y++) {
                    cursor.set(x, y, z);
                    level.setBlock(cursor, Blocks.PACKED_ICE.defaultBlockState(), 2);
                }
            }
        }

        // 占地外坡面收边：高差小的削成缓坡提前收坡，高差大的保留并做成有起伏的悬崖，不再出现生硬的垂直断面。
        int rx0 = Math.max(chunkBox.minX(), ox - BLEND_MARGIN);
        int rx1 = Math.min(chunkBox.maxX(), ox + IceCastleStructure.SIZE_X - 1 + BLEND_MARGIN);
        int rz0 = Math.max(chunkBox.minZ(), oz - BLEND_MARGIN);
        int rz1 = Math.min(chunkBox.maxZ(), oz + IceCastleStructure.SIZE_Z - 1 + BLEND_MARGIN);
        for (int x = rx0; x <= rx1; x++) {
            for (int z = rz0; z <= rz1; z++) {
                int dx = x < ox ? ox - x : (x > ox + IceCastleStructure.SIZE_X - 1 ? x - (ox + IceCastleStructure.SIZE_X - 1) : 0);
                int dz = z < oz ? oz - z : (z > oz + IceCastleStructure.SIZE_Z - 1 ? z - (oz + IceCastleStructure.SIZE_Z - 1) : 0);
                int d = Math.max(dx, dz);
                if (d <= 0 || d > BLEND_MARGIN) {
                    continue;
                }
                int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                int groundTop = surfaceY - 1;
                int drop = groundTop - flatGroundY;
                if (drop <= 0) {
                    continue;
                }
                if (drop >= CLIFF_MIN_HEIGHT) {
                    // 高差大：做成悬崖。只对紧挨占地的两圈做崎岖造型，其余保持原坡不动
                    if (d <= CLIFF_EDGE_WIDTH) {
                        // 顶面在 0~2 格范围内随机起伏，打破笔直的崖顶线
                        int jag = Math.floorMod(hash(x, z, 1), 3);
                        int newTop = Math.max(flatGroundY + 2, groundTop - jag);
                        if (newTop > groundTop) {
                            newTop = groundTop;
                        }
                        for (int y = newTop + 1; y <= surfaceY; y++) {
                            cursor.set(x, y, z);
                            if (!level.getBlockState(cursor).isAir()) {
                                level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                        // 崖面：顶面覆雪，下面几层换成岩石/冰的混合，避免露出草皮泥土断面
                        cursor.set(x, newTop, z);
                        level.setBlock(cursor, Blocks.SNOW_BLOCK.defaultBlockState(), 2);
                        for (int k = 1; k <= 3; k++) {
                            int y = newTop - k;
                            if (y <= flatGroundY) {
                                break;
                            }
                            cursor.set(x, y, z);
                            level.setBlock(cursor, cliffMaterial(hash(x, z, 10 + k)), 2);
                        }
                    }
                } else {
                    // 高差小：按 1:2 的坡度把坡面向外铺开（坡长 = 高差×2+1，最多到过渡带宽），
                    // 到占地边缘正好降回平坦线，形成自然的缓坡而不是一刀切的断面
                    int rampLen = Math.min(BLEND_MARGIN, drop * RAMP_RUN_PER_DROP + 1);
                    if (d <= rampLen) {
                        int targetTop = flatGroundY
                            + (int)Math.round((double)drop * (d - 1) / Math.max(1, rampLen - 1));
                        if (targetTop < groundTop) {
                            for (int y = targetTop + 1; y <= surfaceY; y++) {
                                cursor.set(x, y, z);
                                if (!level.getBlockState(cursor).isAir()) {
                                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                                }
                            }
                        }
                    }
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

    /** 位置哈希：同一世界同一坐标结果固定，用来给悬崖边缘做不规则起伏和材质混合 */
    private static int hash(int x, int z, int salt) {
        int h = x * 374761393 + z * 668265263 + salt * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }

    /** 悬崖崖面的混合材质（岩石与冰交错，形成冰崖质感） */
    private static net.minecraft.world.level.block.state.BlockState cliffMaterial(int h) {
        return switch (Math.floorMod(h, 5)) {
            case 0 -> Blocks.PACKED_ICE.defaultBlockState();
            case 1 -> Blocks.STONE.defaultBlockState();
            case 2 -> Blocks.BLUE_ICE.defaultBlockState();
            case 3 -> Blocks.GRAVEL.defaultBlockState();
            default -> Blocks.PACKED_ICE.defaultBlockState();
        };
    }
}
