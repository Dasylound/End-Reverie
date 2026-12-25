package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/**
 * 末地城加建：保留原版主塔不变，在其上方加建更大的一层宫殿，
 * 宫殿附近空中加少量悬空房屋与天桥，地面城附近随机分布大房屋。
 * 生成范围与绯菌系列互斥。
 */
public class EndCityExpansionPiece extends StructurePiece {
    private final BlockPos origin;
    private final Rotation rotation;
    private final long seed;

    public EndCityExpansionPiece(StructurePieceType type, BlockPos origin, Rotation rotation, long seed) {
        super(type, 0, new BoundingBox(
            origin.getX() - 72, origin.getY() - 12, origin.getZ() - 72,
            origin.getX() + 72, origin.getY() + 52, origin.getZ() + 72));
        this.origin = origin;
        this.rotation = rotation;
        this.seed = seed;
    }

    public EndCityExpansionPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(EndReverie.END_CITY_EXPANSION.get(), tag);
        this.origin = new BlockPos(tag.getInt("X").orElse(0), tag.getInt("Y").orElse(0), tag.getInt("Z").orElse(0));
        this.rotation = Rotation.valueOf(tag.getString("Rot").orElse("NONE"));
        this.seed = tag.getLong("Seed").orElse(0L);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("X", origin.getX());
        tag.putInt("Y", origin.getY());
        tag.putInt("Z", origin.getZ());
        tag.putString("Rot", rotation.name());
        tag.putLong("Seed", seed);
    }

    @Override public void addChildren(StructurePiece piece, net.minecraft.world.level.levelgen.structure.StructurePieceAccessor accessor, RandomSource random) {}

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pos) {
        RandomSource rnd = RandomSource.create(seed ^ (origin.getX() * 341873128712L) ^ (origin.getZ() * 132897987541L));
        // 与绯菌系列互斥：清空加建范围内已有的绯菌岩/绯菌/睡菌/幕
        clearFungusInCityArea(level, chunkBox);
        // 上方大宫殿
        buildPalace(level, chunkBox, rnd);
        // 空中悬空房屋 + 天桥
        buildFloatingHouses(level, chunkBox, rnd);
        // 地面大房屋
        buildGroundHouses(level, chunkBox, rnd);
    }

    /** 相对坐标按末地城朝向旋转后转世界坐标。 */
    private BlockPos world(int rx, int ry, int rz) {
        int x = rx, z = rz;
        switch (rotation) {
            case CLOCKWISE_90 -> { x = -rz; z = rx; }
            case CLOCKWISE_180 -> { x = -rx; z = -rz; }
            case COUNTERCLOCKWISE_90 -> { x = rz; z = -rx; }
            default -> {}
        }
        return origin.offset(x, ry, z);
    }

    private static void set(ServerLevelAccessor level, BoundingBox chunkBox, BlockPos pos, BlockState state) {
        if (pos.getY() < level.getMinY() + 1 || pos.getY() >= level.getMaxY() - 1) return;
        if (pos.getX() < chunkBox.minX() || pos.getX() > chunkBox.maxX()
            || pos.getZ() < chunkBox.minZ() || pos.getZ() > chunkBox.maxZ()) return;
        level.setBlock(pos, state, 3);
    }

    private static void clear(ServerLevelAccessor level, BoundingBox chunkBox, BlockPos pos) {
        if (pos.getY() < level.getMinY() + 1 || pos.getY() >= level.getMaxY() - 1) return;
        if (pos.getX() < chunkBox.minX() || pos.getX() > chunkBox.maxX()
            || pos.getZ() < chunkBox.minZ() || pos.getZ() > chunkBox.maxZ()) return;
        BlockState state = level.getBlockState(pos);
        if (state.is(EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get())
            || state.is(EndReverie.CRIMSON_FUNGUS_BLOCK.get())
            || state.is(EndReverie.SLEEPING_FUNGUS_BLOCK.get())
            || state.getFluidState().getType().isSame(EndReverie.MO_SOURCE.get())) {
            level.setBlock(pos, state.is(EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get())
                ? Blocks.END_STONE.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private void clearFungusInCityArea(ServerLevelAccessor level, BoundingBox chunkBox) {
        for (int dx = -64; dx <= 64; dx += 2) {
            for (int dz = -64; dz <= 64; dz += 2) {
                for (int dy = -8; dy <= 48; dy += 2) {
                    clear(level, chunkBox, world(dx, dy, dz));
                }
            }
        }
    }

    /** 宫殿：在原塔上方 26 格起，24×24×14，柱子从塔顶托起，带露台与末地烛。 */
    private void buildPalace(ServerLevelAccessor level, BoundingBox chunkBox, RandomSource rnd) {
        int baseY = 26;
        int w = 12; // 半宽，总宽 24
        int h = 14;
        BlockState purpur = Blocks.PURPUR_BLOCK.defaultBlockState();
        BlockState pillar = Blocks.PURPUR_PILLAR.defaultBlockState();
        BlockState brick = Blocks.END_STONE_BRICKS.defaultBlockState();
        BlockState chiseled = Blocks.PURPUR_PILLAR.defaultBlockState();
        BlockState slab = Blocks.PURPUR_SLAB.defaultBlockState();
        BlockState rod = Blocks.END_ROD.defaultBlockState();

        // 支撑柱：从塔顶连到宫殿地板
        for (int cx : new int[]{-9, 9}) {
            for (int cz : new int[]{-9, 9}) {
                for (int y = 18; y < baseY; y++) {
                    set(level, chunkBox, world(cx, y, cz), pillar);
                }
            }
        }
        // 宫殿地板与露台边
        for (int dx = -w - 2; dx <= w + 2; dx++) {
            for (int dz = -w - 2; dz <= w + 2; dz++) {
                set(level, chunkBox, world(dx, baseY, dz), brick);
                if (Math.abs(dx) == w + 2 || Math.abs(dz) == w + 2) {
                    set(level, chunkBox, world(dx, baseY + 1, dz), slab);
                }
            }
        }
        // 四面外墙、窗与柱
        for (int y = baseY + 1; y <= baseY + h; y++) {
            for (int dx = -w; dx <= w; dx++) {
                for (int dz = -w; dz <= w; dz++) {
                    boolean edgeX = Math.abs(dx) == w;
                    boolean edgeZ = Math.abs(dz) == w;
                    if (!edgeX && !edgeZ) continue;
                    boolean corner = edgeX && edgeZ;
                    boolean pilaster = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                    boolean window = !corner && !pilaster && ((y - baseY) % 5 == 2 || (y - baseY) % 5 == 3);
                    BlockState state = corner || pilaster ? pillar
                        : window ? Blocks.AIR.defaultBlockState() : purpur;
                    set(level, chunkBox, world(dx, y, dz), state);
                }
            }
        }
        // 屋顶与阶梯式穹顶
        for (int dx = -w - 1; dx <= w + 1; dx++) {
            for (int dz = -w - 1; dz <= w + 1; dz++) {
                set(level, chunkBox, world(dx, baseY + h + 1, dz), purpur);
            }
        }
        for (int layer = 0; layer < 4; layer++) {
            int r = w - 2 - layer * 3;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) == r || Math.abs(dz) == r || layer == 3) {
                        set(level, chunkBox, world(dx, baseY + h + 2 + layer, dz), layer == 3 ? chiseled : purpur);
                    }
                }
            }
        }
        // 内部立柱与末地烛
        for (int cx : new int[]{-5, 5}) {
            for (int cz : new int[]{-5, 5}) {
                for (int y = baseY + 1; y < baseY + h; y++) {
                    set(level, chunkBox, world(cx, y, cz), pillar);
                }
                set(level, chunkBox, world(cx, baseY + 1, cz), rod);
            }
        }
        // 南侧大门
        for (int dx = -2; dx <= 2; dx++) {
            for (int y = baseY + 1; y <= baseY + 5; y++) {
                set(level, chunkBox, world(dx, y, -w), Blocks.AIR.defaultBlockState());
            }
        }
        // 少量宝箱（固定位置，保证确定性）
        set(level, chunkBox, world(0, baseY + 1, 6), Blocks.CHEST.defaultBlockState());
        if (rnd.nextBoolean()) {
            set(level, chunkBox, world(7, baseY + 1, 0), Blocks.CHEST.defaultBlockState());
        }
    }

    /** 宫殿附近空中少量悬空房屋与天桥。 */
    private void buildFloatingHouses(ServerLevelAccessor level, BoundingBox chunkBox, RandomSource rnd) {
        int[][] spots = {{-23, 27, -18}, {24, 30, -16}, {-20, 25, 23}, {22, 28, 22}};
        int count = 2 + rnd.nextInt(2); // 少量：2~3 间
        for (int i = 0; i < count; i++) {
            int[] s = spots[i];
            int hx = s[0], hy = s[1], hz = s[2];
            // 小屋 9×7×9
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    set(level, chunkBox, world(hx + dx, hy, hz + dz), Blocks.END_STONE_BRICKS.defaultBlockState());
                    set(level, chunkBox, world(hx + dx, hy + 6, hz + dz), Blocks.PURPUR_BLOCK.defaultBlockState());
                    for (int y = hy + 1; y < hy + 6; y++) {
                        boolean edge = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                        if (edge) {
                            boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 4;
                            set(level, chunkBox, world(hx + dx, y, hz + dz),
                                corner ? Blocks.PURPUR_PILLAR.defaultBlockState()
                                    : (y == hy + 3 && (dx == 0 || dz == 0)) ? Blocks.AIR.defaultBlockState()
                                    : Blocks.PURPUR_BLOCK.defaultBlockState());
                        }
                    }
                }
            }
            set(level, chunkBox, world(hx, hy + 1, hz), Blocks.END_ROD.defaultBlockState());
            // 天桥连向宫殿（宽 3 格，带栏杆）
            int steps = Math.max(Math.abs(hx), Math.abs(hz));
            for (int t = 0; t <= steps; t += 2) {
                double f = t / (double) steps;
                int bx = (int) Math.round(hx * (1.0 - f));
                int bz = (int) Math.round(hz * (1.0 - f));
                int by = (int) Math.round(hy + (27 - hy) * f);
                for (int w = -1; w <= 1; w++) {
                    boolean alongX = Math.abs(hx) >= Math.abs(hz);
                    int px = bx + (alongX ? 0 : w);
                    int pz = bz + (alongX ? w : 0);
                    set(level, chunkBox, world(px, by, pz), Blocks.PURPUR_BLOCK.defaultBlockState());
                    if (w != 0) {
                        set(level, chunkBox, world(px, by + 1, pz), Blocks.PURPUR_SLAB.defaultBlockState());
                    }
                }
            }
        }
    }

    /** 地面离城附近随机加入大房屋。 */
    private void buildGroundHouses(ServerLevelAccessor level, BoundingBox chunkBox, RandomSource rnd) {
        int[][] spots = {{34, 20}, {-38, 26}, {26, -36}, {-30, -32}, {44, -8}};
        int count = 3 + rnd.nextInt(2); // 3~4 间
        for (int i = 0; i < count; i++) {
            int[] s = spots[i];
            int hx = s[0] + rnd.nextInt(7) - 3;
            int hz = s[1] + rnd.nextInt(7) - 3;
            int groundY = findGround(level, world(hx, 0, hz));
            if (groundY == Integer.MIN_VALUE || groundY < 20 || groundY > 100) continue;
            // 12×10×10 大房屋
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    set(level, chunkBox, world(hx + dx, groundY, hz + dz), Blocks.END_STONE_BRICKS.defaultBlockState());
                    set(level, chunkBox, world(hx + dx, groundY + 9, hz + dz), Blocks.PURPUR_BLOCK.defaultBlockState());
                    for (int y = groundY + 1; y < groundY + 9; y++) {
                        boolean edge = Math.abs(dx) == 6 || Math.abs(dz) == 5;
                        if (!edge) continue;
                        boolean corner = Math.abs(dx) == 6 && Math.abs(dz) == 5;
                        boolean door = dz == -5 && Math.abs(dx) <= 1 && y <= groundY + 3;
                        boolean window = !corner && ((y - groundY) == 4 || (y - groundY) == 5)
                            && (dx % 3 == 0 || dz % 3 == 0);
                        set(level, chunkBox, world(hx + dx, y, hz + dz),
                            door || window ? Blocks.AIR.defaultBlockState()
                                : corner ? Blocks.PURPUR_PILLAR.defaultBlockState()
                                : Blocks.PURPUR_BLOCK.defaultBlockState());
                    }
                }
            }
            // 屋顶小尖顶与末地烛
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    set(level, chunkBox, world(hx + dx, groundY + 10, hz + dz), Blocks.PURPUR_SLAB.defaultBlockState());
                }
            }
            set(level, chunkBox, world(hx, groundY + 1, hz), Blocks.END_ROD.defaultBlockState());
        }
    }

    private static int findGround(BlockGetter level, BlockPos pos) {
        for (int y = 110; y >= level.getMinY() + 4; y--) {
            BlockPos p = new BlockPos(pos.getX(), y, pos.getZ());
            if (level.getBlockState(p).is(Blocks.END_STONE)
                || level.getBlockState(p).is(EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get())) {
                if (level.getBlockState(p.above()).isAir() && level.getBlockState(p.above(2)).isAir()) return y;
            }
        }
        return Integer.MIN_VALUE;
    }
}
