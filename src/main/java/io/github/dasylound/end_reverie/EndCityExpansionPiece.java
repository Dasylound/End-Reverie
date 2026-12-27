package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/**
 * 末地城扩建的后处理片段：
 * - 在上层大殿（原版宽塔模板）内部补 1 个木桶 + 2 个箱子，全部塞入末地城战利品表；
 * - 在离城较近的地面建 2~3 栋大房屋（参考村庄布局，层高比村庄高得多）；
 * - 本片段自身不生成宫殿/悬空楼阁，建筑本体是原版模板扩建（见 {@link EndCityExpansion}）。
 */
public class EndCityExpansionPiece extends StructurePiece {
    /** 相对末地城起点的半径：覆盖原版扩建与地面房屋区域。 */
    private static final int RADIUS = 64;

    private final BlockPos origin;
    private final Rotation rotation;
    private final long seed;
    /** 大殿内额外战利品容器候选点：[0]=木桶，其余为箱子；空表示无（旧存档/未扩建成功）。 */
    private final BlockPos[] lootSpots;

    public EndCityExpansionPiece(StructurePieceType type, BlockPos origin, Rotation rotation, long seed,
                                 BlockPos[] lootSpots) {
        super(type, 0, new BoundingBox(
            origin.getX() - RADIUS, origin.getY() - 10, origin.getZ() - RADIUS,
            origin.getX() + RADIUS, origin.getY() + 64, origin.getZ() + RADIUS));
        this.origin = origin;
        this.rotation = rotation;
        this.seed = seed;
        this.lootSpots = lootSpots == null ? new BlockPos[0] : lootSpots;
    }

    public EndCityExpansionPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(EndReverie.END_CITY_EXPANSION.get(), tag);
        this.origin = new BlockPos(tag.getInt("X").orElse(0), tag.getInt("Y").orElse(0), tag.getInt("Z").orElse(0));
        this.rotation = Rotation.valueOf(tag.getString("Rot").orElse("NONE"));
        this.seed = tag.getLong("Seed").orElse(0L);
        int[] flat = tag.getIntArray("Spots").orElse(new int[0]);
        int n = flat.length / 3;
        this.lootSpots = new BlockPos[n];
        for (int i = 0; i < n; i++) {
            this.lootSpots[i] = new BlockPos(flat[i * 3], flat[i * 3 + 1], flat[i * 3 + 2]);
        }
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("X", origin.getX());
        tag.putInt("Y", origin.getY());
        tag.putInt("Z", origin.getZ());
        tag.putString("Rot", rotation.name());
        tag.putLong("Seed", seed);
        int[] flat = new int[lootSpots.length * 3];
        for (int i = 0; i < lootSpots.length; i++) {
            flat[i * 3] = lootSpots[i].getX();
            flat[i * 3 + 1] = lootSpots[i].getY();
            flat[i * 3 + 2] = lootSpots[i].getZ();
        }
        tag.putIntArray("Spots", flat);
    }

    @Override
    public void addChildren(StructurePiece piece, net.minecraft.world.level.levelgen.structure.StructurePieceAccessor accessor, RandomSource random) {}

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pos) {
        RandomSource rnd = RandomSource.create(seed ^ (origin.getX() * 341873128712L) ^ (origin.getZ() * 132897987541L));
        // 大殿内额外战利品容器（每个点只由所在区块处理一次）
        if (lootSpots.length > 0) {
            placeLootNear(level, chunkBox, lootSpots[0], Blocks.BARREL.defaultBlockState());
        }
        for (int i = 1; i < lootSpots.length; i++) {
            placeLootNear(level, chunkBox, lootSpots[i], Blocks.CHEST.defaultBlockState());
        }
        // 地面大房屋
        buildGroundHouses(level, chunkBox, rnd);
    }

    /** 在锚点附近（限当前区块内）找一个室内地板空位放容器，并塞入末地城战利品表。 */
    private static void placeLootNear(WorldGenLevel level, BoundingBox chunkBox, BlockPos anchor, BlockState state) {
        if (!chunkBox.isInside(anchor)) return;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= 3; dy++) {
            for (int dx = 0; dx <= 2; dx++) {
                int[] xs = dx == 0 ? new int[]{0} : new int[]{dx, -dx};
                for (int dz = 0; dz <= 2; dz++) {
                    int[] zs = dz == 0 ? new int[]{0} : new int[]{dz, -dz};
                    for (int ox : xs) {
                        for (int oz : zs) {
                            cursor.set(anchor.getX() + ox, anchor.getY() + dy, anchor.getZ() + oz);
                            if (!chunkBox.isInside(cursor)) continue;
                            if (!level.isEmptyBlock(cursor) || !level.isEmptyBlock(cursor.above())) continue;
                            BlockState below = level.getBlockState(cursor.below());
                            if (below.isAir() || !below.getFluidState().isEmpty()) continue;
                            BlockPos spot = cursor.immutable();
                            level.setBlock(spot, state, 3);
                            RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), spot, BuiltInLootTables.END_CITY_TREASURE);
                            return;
                        }
                    }
                }
            }
        }
    }

    /** 相对坐标按末地城朝向旋转后转世界坐标。 */
    private int[] worldXZ(int rx, int rz) {
        int x = rx, z = rz;
        switch (rotation) {
            case CLOCKWISE_90 -> { x = -rz; z = rx; }
            case CLOCKWISE_180 -> { x = -rx; z = -rz; }
            case COUNTERCLOCKWISE_90 -> { x = rz; z = -rx; }
            default -> {}
        }
        return new int[]{origin.getX() + x, origin.getZ() + z};
    }

    private static void set(ServerLevelAccessor level, BoundingBox chunkBox, BlockPos pos, BlockState state) {
        if (pos.getY() < level.getMinY() + 1 || pos.getY() >= level.getMaxY() - 1) return;
        if (!chunkBox.isInside(pos)) return;
        level.setBlock(pos, state, 3);
    }

    /** 地面大房屋：离城 15~22 格，参考村庄布局但每层净高 6 格、两层 + 高层屋顶。 */
    private void buildGroundHouses(WorldGenLevel level, BoundingBox chunkBox, RandomSource rnd) {
        int[][] spots = {{32, 28}, {-34, 30}, {30, -32}, {-30, -30}, {40, 4}};
        int count = 2 + rnd.nextInt(2); // 2~3 栋
        int floorY = origin.getY();
        for (int i = 0; i < count; i++) {
            int hx = spots[i][0] + rnd.nextInt(5) - 2;
            int hz = spots[i][1] + rnd.nextInt(5) - 2;
            int[] p = worldXZ(hx, hz);
            buildCityHouse(level, chunkBox, p[0], floorY, p[1]);
        }
    }

    /**
     * 一栋大房屋：底面 11×13（半宽 W=5 / 半长 L=6），
     * 一层墙高 7、二层墙高 6（村庄层高 3 的两倍），金字塔式紫珀屋顶，木门、玻璃窗、梯子上下层。
     */
    private static void buildCityHouse(WorldGenLevel level, BoundingBox chunkBox, int cx, int floorY, int cz) {
        final int W = 5, L = 6, H1 = 7, H2 = 6;
        BlockState stone = Blocks.END_STONE_BRICKS.defaultBlockState();
        BlockState purpur = Blocks.PURPUR_BLOCK.defaultBlockState();
        BlockState pillar = Blocks.PURPUR_PILLAR.defaultBlockState();
        BlockState glass = Blocks.WHITE_STAINED_GLASS.defaultBlockState();
        BlockState slab = Blocks.PURPUR_SLAB.defaultBlockState();
        BlockState lamp = Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN);

        // 地基（向下 6 格，外扩 1 格）全用末地石砖，直接覆盖地面末地石，避免悬空或地板被卡掉
        for (int x = -W - 1; x <= W + 1; x++) {
            for (int z = -L - 1; z <= L + 1; z++) {
                for (int y = -6; y <= -1; y++) {
                    set(level, chunkBox, new BlockPos(cx + x, floorY + y, cz + z), stone);
                }
            }
        }
        // 地板：先清掉室内上方凸起的地面末地石，再无脑铺满末地石砖
        for (int x = -W; x <= W; x++) {
            for (int z = -L; z <= L; z++) {
                for (int y = 1; y <= 2; y++) {
                    BlockPos p = new BlockPos(cx + x, floorY + y, cz + z);
                    if (chunkBox.isInside(p) && level.getBlockState(p).is(Blocks.END_STONE)) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                set(level, chunkBox, new BlockPos(cx + x, floorY, cz + z), stone);
            }
        }

        int floor2 = floorY + H1 + 1;        // 二层楼板
        int wall2Top = floor2 + H2;          // 二层墙顶
        int roofY = wall2Top + 1;            // 屋顶底
        // 墙体（含楼板）
        for (int y = floorY + 1; y <= wall2Top; y++) {
            boolean second = y > floor2;
            int rel = second ? y - (floor2 + 1) : y - (floorY + 1);
            for (int x = -W; x <= W; x++) {
                for (int z = -L; z <= L; z++) {
                    boolean edgeX = Math.abs(x) == W;
                    boolean edgeZ = Math.abs(z) == L;
                    if (!edgeX && !edgeZ) {
                        if (y == floor2) set(level, chunkBox, new BlockPos(cx + x, y, cz + z), purpur);
                        continue;
                    }
                    if (y == floor2) {
                        set(level, chunkBox, new BlockPos(cx + x, y, cz + z), purpur);
                        continue;
                    }
                    boolean corner = edgeX && edgeZ;
                    boolean door = !second && edgeZ && z == L && (x == 0 || x == 1) && rel <= 2;
                    if (door) continue; // 留给高 3 宽 2 的末地石大门
                    boolean window = !corner && (rel == 3 || rel == 4)
                        && Math.floorMod(edgeZ ? x : z, 4) == 0;
                    BlockState state;
                    if (corner) {
                        state = pillar;
                    } else if (window) {
                        state = glass;
                    } else {
                        state = ((Math.abs(x) + Math.abs(z)) & 1) == 0 ? stone : purpur;
                    }
                    set(level, chunkBox, new BlockPos(cx + x, y, cz + z), state);
                }
            }
        }
        // 末地石大门：门轴在 (cx+1, floorY+1, cz+L)，朝南，沿西侧展开 2 格、向上 3 格
        BlockState gate = EndReverie.END_STONE_GATE_BLOCK.get().defaultBlockState()
            .setValue(EndStoneGateBlock.FACING, Direction.SOUTH);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 2; col++) {
                set(level, chunkBox, new BlockPos(cx + 1 - col, floorY + 1 + row, cz + L),
                    gate.setValue(EndStoneGateBlock.SLOT, row * 2 + col));
            }
        }
        // 梯子：靠西墙内侧，从一层地板通到二层
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST);
        for (int y = floorY + 1; y <= floor2 + 1; y++) {
            set(level, chunkBox, new BlockPos(cx - W + 1, y, cz - L + 1), ladder);
        }
        // 屋顶：外扩 1 格紫珀台阶檐 + 4 层金字塔式收窄，顶部封盖
        for (int x = -W - 1; x <= W + 1; x++) {
            for (int z = -L - 1; z <= L + 1; z++) {
                set(level, chunkBox, new BlockPos(cx + x, roofY, cz + z), slab);
            }
        }
        for (int k = 1; k <= 4; k++) {
            int ax = W + 1 - k, az = L + 1 - k;
            int y = roofY + k;
            for (int x = -ax; x <= ax; x++) {
                for (int z = -az; z <= az; z++) {
                    boolean edge = Math.abs(x) == ax || Math.abs(z) == az;
                    BlockState state = k == 4 ? purpur
                        : edge ? (Math.abs(x) == ax && Math.abs(z) == az ? pillar : stone)
                        : slab;
                    set(level, chunkBox, new BlockPos(cx + x, y, cz + z), state);
                }
            }
        }
        // 二层顶部末地烛（挂在屋顶底面下）
        set(level, chunkBox, new BlockPos(cx, roofY - 1, cz), lamp);
        // 室内箱子 / 木桶（都塞末地城战利品）
        placeContainer(level, chunkBox, new BlockPos(cx + 3, floorY + 1, cz - 4), Blocks.CHEST.defaultBlockState());
        placeContainer(level, chunkBox, new BlockPos(cx + 3, floor2 + 1, cz - 4), Blocks.CHEST.defaultBlockState());
        placeContainer(level, chunkBox, new BlockPos(cx - 3, floor2 + 1, cz + 4), Blocks.BARREL.defaultBlockState());
        // 门口台阶
        set(level, chunkBox, new BlockPos(cx, floorY, cz + L + 1), stone);
        set(level, chunkBox, new BlockPos(cx, floorY - 1, cz + L + 1), stone);
    }

    private static void placeContainer(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos, BlockState state) {
        if (!chunkBox.isInside(pos)) return;
        level.setBlock(pos, state, 3);
        RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos, BuiltInLootTables.END_CITY_TREASURE);
    }
}
