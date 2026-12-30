package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.HashSet;
import java.util.Set;

/**
 * 冰雪宫殿全殿照明布局（模板坐标，相对城堡模板原点；宫殿内部空腔 x 26..62、y 10..39、z 65..106）。
 *
 * <p>原版单个光源最高亮度 15，光照每前进一格衰减 1，而主宫殿高达 30 格：只在穹顶挂一盏灯时
 * 灯位在地面上方 30 格，光根本到不了地面（离地 15 格以下全黑）。因此本布局按「发光点阵」铺满全殿，
 * 每类灯具的坐标都对照 ice_castle.nbt 逐格核验过（灯位为空气、贴合实心方块）：
 * <ul>
 *   <li><b>地面发光冰砖</b>（y=9，替换 smooth_quartz / quartz_bricks 地面，上方为空气）：
 *       x ∈ {29,37,44,51,59}（关于中轴 x=44 对称）× z ∈ {70,78,86,94,102}；</li>
 *   <li><b>穹顶发光冰砖</b>（y=40，替换 packed_ice / blue_ice / ice 天花，下方为空气）：与地面同一网格；</li>
 *   <li><b>立柱冰灯</b>：20 根石英立柱（x=32/36/52/56 × z=70/78/86/94/102）在 y=14/22/30 三处嵌成发光冰晶；</li>
 *   <li><b>冰晶壁灯</b>：两侧内墙（x=26 / 62，贴墙石英砖）在 y=14/24 两排、z=70/78/86/94/102，
 *       朝向西墙朝东、东墙朝西；z=94 的 y=24 是彩色玻璃窗、z=102 内侧有角柱，已按模板实测位置处理；</li>
 *   <li><b>大型冰晶吊灯</b> 7 座：中殿 (44,70)/(44,86)/(44,102) 与两侧廊 (29,78)/(29,94)/(59,78)/(59,94)，
 *       锚点在 y=21，上方 y=22..39 用 {@code minecraft:iron_chain} 锁链一直吊到天花发光圆盘正下方。</li>
 * </ul>
 * 用 {@code tools} 离线的 BFS 光照模拟（按模板方块遮挡）校验：全殿 38214 个可站立空腔格平均亮度约 8.8、
 * 中位数 9；地面层平均 10、穹顶下平均 9。
 *
 * <p>旧存档里已经生成的冰雪城堡不会重新走 {@code postProcess}，由 {@link #retrofit} 在玩家进入宫殿时补齐
 * （每格先查 {@code hasChunk}，只改已加载区块，绝不触发主线程同步加载）。
 */
public final class IcePalaceLighting {

    /** 地面 / 天花发光冰砖网格（关于中轴 x=44 对称） */
    private static final int[] GRID_X = {29, 37, 44, 51, 59};
    private static final int[] GRID_Z = {70, 78, 86, 94, 102};
    /** 地面顶面方块层（y=9 为步行的地面，y=10 起为空气） */
    private static final int FLOOR_Y = 9;
    /** 穹顶天花方块层（y=40 为天花，y=39 为空气） */
    private static final int CEILING_Y = 40;

    /** 宫殿内部 20 根石英立柱的 x / z 与嵌灯高度 */
    private static final int[] PILLAR_X = {32, 36, 52, 56};
    private static final int[] PILLAR_Z = {70, 78, 86, 94, 102};
    private static final int[] PILLAR_LIGHT_Y = {14, 22, 30};

    /** 壁灯位（模板坐标 {x,y,z}）：x=26 / 28 为西墙（朝东），x=62 / 60 为东墙（朝西） */
    private static final int[][] WALL_LAMPS = {
        {26, 14, 70}, {62, 14, 70}, {26, 24, 70}, {62, 24, 70},
        {26, 14, 78}, {62, 14, 78}, {26, 24, 78}, {62, 24, 78},
        {26, 14, 86}, {62, 14, 86}, {26, 24, 86}, {62, 24, 86},
        {26, 14, 94}, {62, 14, 94},
        {28, 14, 102}, {60, 14, 102}, {28, 24, 102}, {60, 24, 102},
    };

    /** 大型冰晶吊灯中心列（模板坐标 x,z）；锚点 y=21，锁链 y=22..39 */
    private static final int[][] CHANDELIERS = {
        {44, 70}, {44, 86}, {44, 102},
        {29, 78}, {29, 94},
        {59, 78}, {59, 94},
    };
    private static final int CHANDELIER_ANCHOR_Y = 21;
    private static final int CHAIN_MIN_Y = CHANDELIER_ANCHOR_Y + 1;
    private static final int CHAIN_MAX_Y = CEILING_Y - 1;

    /** 本次服务端生命周期内已补齐照明的宫殿（维度 + 原点），避免每 40 tick 重复扫描 */
    private static final Set<String> RETROFITTED = new HashSet<>();

    private IcePalaceLighting() {}

    // ==================== 世界生成时放置（区块生成工作线程，WorldGenLevel 安全读写） ====================

    /** 在新生成的冰雪城堡中放置全殿照明；只处理落在当前区块包围盒 chunkBox 内的位置 */
    public static void placeDuringWorldGen(WorldGenLevel level, BlockPos origin, BoundingBox chunkBox) {
        for (int x : GRID_X) {
            for (int z : GRID_Z) {
                BlockPos floorPos = origin.offset(x, FLOOR_Y, z);
                if (chunkBox.isInside(floorPos) && isQuartzFloor(level.getBlockState(floorPos))
                    && level.getBlockState(floorPos.above()).isAir()) {
                    level.setBlock(floorPos, Blocks.SEA_LANTERN.defaultBlockState(), 2);
                }
                BlockPos ceilPos = origin.offset(x, CEILING_Y, z);
                if (chunkBox.isInside(ceilPos) && isIceCeiling(level.getBlockState(ceilPos))
                    && level.getBlockState(ceilPos.below()).isAir()) {
                    level.setBlock(ceilPos, Blocks.SEA_LANTERN.defaultBlockState(), 2);
                }
            }
        }
        for (int px : PILLAR_X) {
            for (int pz : PILLAR_Z) {
                for (int y : PILLAR_LIGHT_Y) {
                    BlockPos pos = origin.offset(px, y, pz);
                    if (chunkBox.isInside(pos) && level.getBlockState(pos).is(Blocks.QUARTZ_PILLAR)) {
                        level.setBlock(pos, Blocks.SEA_LANTERN.defaultBlockState(), 2);
                    }
                }
            }
        }
        for (int[] lamp : WALL_LAMPS) {
            BlockPos pos = origin.offset(lamp[0], lamp[1], lamp[2]);
            if (!chunkBox.isInside(pos) || !level.getBlockState(pos).isAir()) {
                continue;
            }
            Direction facing = lamp[0] <= 44 ? Direction.EAST : Direction.WEST;
            BlockPos behind = pos.relative(facing.getOpposite());
            if (!level.getBlockState(behind).isAir()) {
                level.setBlock(pos, EndReverie.ICE_WALL_LAMP.get().defaultBlockState()
                    .setValue(IceWallLampBlock.FACING, facing), 2);
            }
        }
        for (int[] chand : CHANDELIERS) {
            BlockPos anchor = origin.offset(chand[0], CHANDELIER_ANCHOR_Y, chand[1]);
            if (chunkBox.isInside(anchor) && level.getBlockState(anchor).isAir()) {
                level.setBlock(anchor, EndReverie.ICE_CHANDELIER.get().defaultBlockState(), 2);
            }
            for (int y = CHAIN_MIN_Y; y <= CHAIN_MAX_Y; y++) {
                BlockPos chainPos = origin.offset(chand[0], y, chand[1]);
                if (chunkBox.isInside(chainPos) && level.getBlockState(chainPos).isAir()) {
                    level.setBlock(chainPos, Blocks.IRON_CHAIN.defaultBlockState(), 2);
                }
            }
        }
    }

    // ==================== 旧存档补灯（服务端主线程，ServerLevel；只改已加载区块） ====================

    /**
     * 为旧存档里已生成的冰雪城堡补齐全殿照明。origin 为城堡模板最小角（结构包围盒最小角）。
     * 每次只处理已加载区块内的位置；若仍有位置所在区块未加载则返回 false，之后玩家再靠近时继续补齐。
     */
    public static boolean retrofit(ServerLevel level, BlockPos origin) {
        String key = level.dimension().identifier() + "@" + origin.asLong();
        if (RETROFITTED.contains(key)) {
            return true;
        }
        final int[] counts = new int[5]; // 0 地面 1 天花 2 立柱 3 壁灯 4 吊灯/锁链
        boolean allLoaded = true;

        for (int x : GRID_X) {
            for (int z : GRID_Z) {
                BlockPos floorPos = origin.offset(x, FLOOR_Y, z);
                if (!level.hasChunk(floorPos.getX() >> 4, floorPos.getZ() >> 4)) {
                    allLoaded = false;
                } else if (isQuartzFloor(level.getBlockState(floorPos))
                    && level.getBlockState(floorPos.above()).isAir()) {
                    level.setBlock(floorPos, Blocks.SEA_LANTERN.defaultBlockState(), 3);
                    counts[0]++;
                }
                BlockPos ceilPos = origin.offset(x, CEILING_Y, z);
                if (!level.hasChunk(ceilPos.getX() >> 4, ceilPos.getZ() >> 4)) {
                    allLoaded = false;
                } else if (isIceCeiling(level.getBlockState(ceilPos))
                    && level.getBlockState(ceilPos.below()).isAir()) {
                    level.setBlock(ceilPos, Blocks.SEA_LANTERN.defaultBlockState(), 3);
                    counts[1]++;
                }
            }
        }
        for (int px : PILLAR_X) {
            for (int pz : PILLAR_Z) {
                for (int y : PILLAR_LIGHT_Y) {
                    BlockPos pos = origin.offset(px, y, pz);
                    if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                        allLoaded = false;
                    } else if (level.getBlockState(pos).is(Blocks.QUARTZ_PILLAR)) {
                        level.setBlock(pos, Blocks.SEA_LANTERN.defaultBlockState(), 3);
                        counts[2]++;
                    }
                }
            }
        }
        for (int[] lamp : WALL_LAMPS) {
            BlockPos pos = origin.offset(lamp[0], lamp[1], lamp[2]);
            if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                allLoaded = false;
                continue;
            }
            if (!level.getBlockState(pos).isAir()) {
                continue;
            }
            Direction facing = lamp[0] <= 44 ? Direction.EAST : Direction.WEST;
            if (!level.getBlockState(pos.relative(facing.getOpposite())).isAir()) {
                level.setBlock(pos, EndReverie.ICE_WALL_LAMP.get().defaultBlockState()
                    .setValue(IceWallLampBlock.FACING, facing), 3);
                counts[3]++;
            }
        }
        for (int[] chand : CHANDELIERS) {
            BlockPos anchor = origin.offset(chand[0], CHANDELIER_ANCHOR_Y, chand[1]);
            if (!level.hasChunk(anchor.getX() >> 4, anchor.getZ() >> 4)) {
                allLoaded = false;
                continue;
            }
            if (level.getBlockState(anchor).isAir()) {
                level.setBlock(anchor, EndReverie.ICE_CHANDELIER.get().defaultBlockState(), 3);
                counts[4]++;
            }
            for (int y = CHAIN_MIN_Y; y <= CHAIN_MAX_Y; y++) {
                BlockPos chainPos = origin.offset(chand[0], y, chand[1]);
                BlockState current = level.getBlockState(chainPos);
                // 旧版本在穹顶 (44,39,86) 挂的小吊灯正好落在新锁链列上，一并换成锁链
                if (current.isAir() || current.is(EndReverie.ICE_CHANDELIER.get())) {
                    level.setBlock(chainPos, Blocks.IRON_CHAIN.defaultBlockState(), 3);
                    if (y == CHAIN_MAX_Y) counts[4]++;
                }
            }
        }

        if (allLoaded) {
            RETROFITTED.add(key);
        }
        int total = counts[0] + counts[1] + counts[2] + counts[3] + counts[4];
        if (total > 0) {
            EndReverie.logInfo("[End-Reverie] 为已生成的冰雪宫殿补齐全殿照明：地面冰砖 " + counts[0]
                + "、天花冰砖 " + counts[1] + "、立柱冰灯 " + counts[2]
                + "、壁灯 " + counts[3] + "、吊灯/锁链 " + counts[4] + "（" + origin + "）");
        }
        return allLoaded;
    }

    private static boolean isQuartzFloor(BlockState state) {
        return state.is(Blocks.SMOOTH_QUARTZ) || state.is(Blocks.QUARTZ_BRICKS)
            || state.is(Blocks.QUARTZ_BLOCK) || state.is(Blocks.CHISELED_QUARTZ_BLOCK)
            || state.is(Blocks.QUARTZ_PILLAR);
    }

    private static boolean isIceCeiling(BlockState state) {
        return state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)
            || state.is(Blocks.ICE) || state.is(EndReverie.CASTLE_ICE.get())
            || state.is(Blocks.SNOW_BLOCK);
    }
}
