package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.accessor.StructureTemplateAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

import java.util.ArrayList;
import java.util.List;

/**
 * 末地城扩建的后处理片段：
 * - 在上层大殿（原版宽塔模板）内部补 1 个木桶 + 2 个箱子，全部塞入末地城战利品表；
 * - 在离城较近的地面建 2~3 栋大房屋（参考村庄布局，层高比村庄高得多）；
 * - 本片段自身不生成宫殿/悬空楼阁，建筑本体是原版模板扩建（见 {@link EndCityExpansion}）。
 */
public class EndCityExpansionPiece extends StructurePiece {
    /** 相对末地城起点的半径：覆盖原版扩建与地面房屋区域。 */
    private static final int RADIUS = 64;
    /** 小概率额外生成的图书馆模板。 */
    private static final Identifier LIBRARY_TEMPLATE = EndReverie.id("rarend_library");
    /** 图书馆生成概率的倒数（1/5 = 20%）。 */
    private static final int LIBRARY_CHANCE = 5;

    private final BlockPos origin;
    private final Rotation rotation;
    private final long seed;
    /** 大殿内额外战利品容器候选点：[0]=木桶，其余为箱子；空表示无（旧存档/未扩建成功）。 */
    private final BlockPos[] lootSpots;
    /** 自建大殿的水平中心与基座 y（x,z,baseY）；null 表示本城走宽塔模板扩建。 */
    private final BlockPos customPalace;

    public EndCityExpansionPiece(StructurePieceType type, BlockPos origin, Rotation rotation, long seed,
                                 BlockPos[] lootSpots, BlockPos customPalace) {
        super(type, 0, new BoundingBox(
            origin.getX() - RADIUS, origin.getY() - 10, origin.getZ() - RADIUS,
            origin.getX() + RADIUS,
            Math.max(origin.getY() + 64,
                customPalace == null ? Integer.MIN_VALUE : customPalace.getY() + EndCityExpansion.CUSTOM_PALACE_HEIGHT + 8),
            origin.getZ() + RADIUS));
        this.origin = origin;
        this.rotation = rotation;
        this.seed = seed;
        this.lootSpots = lootSpots == null ? new BlockPos[0] : lootSpots;
        this.customPalace = customPalace;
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
        this.customPalace = tag.contains("PalaceY")
            ? new BlockPos(tag.getInt("PalaceX").orElse(0), tag.getInt("PalaceY").orElse(0), tag.getInt("PalaceZ").orElse(0))
            : null;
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
        if (customPalace != null) {
            tag.putInt("PalaceX", customPalace.getX());
            tag.putInt("PalaceY", customPalace.getY());
            tag.putInt("PalaceZ", customPalace.getZ());
        }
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
        // 自建大殿（小概率）
        buildCustomPalace(level, chunkBox);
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

    /** 地面大房屋：离城 30~45 格，只在地面完整处建 1~2 层房型；小概率额外生成一栋图书馆。 */
    private void buildGroundHouses(WorldGenLevel level, BoundingBox chunkBox, RandomSource rnd) {
        int[][] spots = {{32, 28}, {-34, 30}, {30, -32}, {-30, -30}, {40, 4}};
        int count = 2 + rnd.nextInt(2); // 2~3 栋候选
        int floorY = origin.getY();
        // 房屋最高到 floorY+21，顶到限高就整片不建，避免被世界高度截断
        if (floorY + 21 >= level.getMaxY() - 1) return;
        List<int[]> houses = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int hx = spots[i][0] + rnd.nextInt(5) - 2;
            int hz = spots[i][1] + rnd.nextInt(5) - 2;
            int[] p = worldXZ(hx, hz);
            if (hasSolidGround(level, p[0], floorY, p[1])) {
                buildCityHouse(level, chunkBox, p[0], floorY, p[1], rnd);
                houses.add(new int[]{p[0], p[1]});
            }
        }
        tryBuildLibrary(level, chunkBox, floorY, houses);
    }

    /**
     * 小概率额外生成一栋图书馆（rarend_library 模板）。候选点在外圈，与普通房屋互不重叠
     * （普通房屋之间不检查）；按独立固定种子判定，各区块得到相同结果。
     */
    private void tryBuildLibrary(WorldGenLevel level, BoundingBox chunkBox, int floorY, List<int[]> houses) {
        RandomSource rnd = RandomSource.create(seed ^ 0x524152454E444C42L);
        if (rnd.nextInt(LIBRARY_CHANCE) != 0) return;
        int[][] candidates = {{0, 52}, {37, 37}, {52, 0}, {37, -37}, {0, -52}, {-37, -37}, {-52, 0}, {-37, 37}};
        int[] order = {0, 1, 2, 3, 4, 5, 6, 7};
        for (int i = order.length - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            int t = order[i];
            order[i] = order[j];
            order[j] = t;
        }
        for (int idx : order) {
            int lx = candidates[idx][0] + rnd.nextInt(5) - 2;
            int lz = candidates[idx][1] + rnd.nextInt(5) - 2;
            int[] p = worldXZ(lx, lz);
            if (overlapsHouse(p[0], p[1], houses)) continue;
            if (!hasSolidGround(level, p[0], floorY, p[1], 6, 6)) continue;
            placeLibrary(level, chunkBox, p[0], floorY, p[1]);
            return;
        }
    }

    /** 15×15 图书馆与房屋（含 1 格屋顶外扩）之间至少留 2 格间隙，不重叠。 */
    private static boolean overlapsHouse(int cx, int cz, List<int[]> houses) {
        for (int[] h : houses) {
            if (Math.abs(cx - h[0]) <= 15 && Math.abs(cz - h[1]) <= 16) return true;
        }
        return false;
    }

    /** 足迹内必须有连续完整的地表（不高于地面 2 格），否则不建，防止悬空。 */
    private static boolean hasSolidGround(WorldGenLevel level, int cx, int floorY, int cz) {
        return hasSolidGround(level, cx, floorY, cz, 5, 6);
    }

    /** 足迹内必须有连续完整的地表（不高于地面 2 格），否则不建，防止悬空。 */
    private static boolean hasSolidGround(WorldGenLevel level, int cx, int floorY, int cz, int halfW, int halfL) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -halfW - 1; x <= halfW + 1; x += 2) {
            for (int z = -halfL - 1; z <= halfL + 1; z += 2) {
                boolean found = false;
                for (int y = floorY + 2; y >= floorY - 2; y--) {
                    cursor.set(cx + x, y, cz + z);
                    if (level.getBlockState(cursor).is(Blocks.END_STONE)) {
                        found = true;
                        break;
                    }
                }
                if (!found) return false;
            }
        }
        return true;
    }

    /**
     * 把图书馆模板放进当前区块：只放置非空气方块（跳过空气与模板里混入的原地形末地石），
     * 只写 chunkBox 内的部分，逐区块放置幂等。随后给箱子挂末地城战利品表，
     * 并给每个雕纹书架随机塞 1~6 本书。
     */
    private void placeLibrary(WorldGenLevel level, BoundingBox chunkBox, int cx, int floorY, int cz) {
        if (!(level.getLevel() instanceof ServerLevel server)) return;
        StructureTemplate template = server.getStructureManager().get(LIBRARY_TEMPLATE).orElse(null);
        if (template == null) return;
        Vec3i size = template.getSize();
        // 模板 y=4 是一层地板，对齐世界地面 floorY：整栋下移 4 格，地下室（模板 y=1~3）才落在地下
        BlockPos origin = new BlockPos(cx - size.getX() / 2, floorY - 4, cz - size.getZ() / 2);
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(Rotation.NONE);
        List<StructureTemplate.Palette> palettes = ((StructureTemplateAccessor) template).endReverie$getPalettes();
        if (palettes == null || palettes.isEmpty()) return;
        if (origin.getY() + size.getY() >= level.getMaxY() - 1) return;
        List<StructureTemplate.StructureBlockInfo> blocks = settings.getRandomPalette(palettes, origin).blocks();

        // 清掉基座列内的原地末地石：世界 origin.y+1~+3 是地下室室内（模板里是空气，
        // 但代码跳过空气不写，这里负责把末地石清开）；+4 是地板层，清掉后模板空气的格（如 2×2 洞口）留空成洞
        for (StructureTemplate.StructureBlockInfo info : blocks) {
            if (info.pos().getY() != 0 || info.state().isAir()) continue;
            int bx = origin.getX() + info.pos().getX();
            int bz = origin.getZ() + info.pos().getZ();
            for (int y = origin.getY() + 1; y <= origin.getY() + 4; y++) {
                BlockPos p = new BlockPos(bx, y, bz);
                if (chunkBox.isInside(p) && level.getBlockState(p).is(Blocks.END_STONE)) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }

        // 一层室内（模板 y=5~6 → 世界 floorY+1~2）的原地末地石凸起（山丘）清成空气，避免卡进室内
        for (StructureTemplate.StructureBlockInfo info : blocks) {
            int ry = info.pos().getY();
            int rx = info.pos().getX(), rz = info.pos().getZ();
            if ((ry != 5 && ry != 6) || rx < 6 || rx > 12 || rz < 2 || rz > 12 || !info.state().isAir()) continue;
            BlockPos p = origin.offset(StructureTemplate.calculateRelativePosition(settings, info.pos()));
            if (!chunkBox.isInside(p) || p.getY() < level.getMinY() || p.getY() >= level.getMaxY()) continue;
            if (level.getBlockState(p).is(Blocks.END_STONE)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            }
        }

        for (StructureTemplate.StructureBlockInfo info : blocks) {
            BlockState state = info.state();
            if (state.isAir() || state.is(Blocks.STRUCTURE_VOID) || state.is(Blocks.END_STONE)) continue;
            BlockPos p = origin.offset(StructureTemplate.calculateRelativePosition(settings, info.pos()));
            if (!chunkBox.isInside(p) || p.getY() < level.getMinY() || p.getY() >= level.getMaxY()) continue;
            level.setBlock(p, state, 3);
        }

        // 容器装饰：只处理当前区块内的方块，按坐标派生确定性随机数
        int x0 = Math.max(chunkBox.minX(), origin.getX());
        int x1 = Math.min(chunkBox.maxX(), origin.getX() + size.getX() - 1);
        int y0 = Math.max(chunkBox.minY(), origin.getY());
        int y1 = Math.min(chunkBox.maxY(), origin.getY() + size.getY() - 1);
        int z0 = Math.max(chunkBox.minZ(), origin.getZ());
        int z1 = Math.min(chunkBox.maxZ(), origin.getZ() + size.getZ() - 1);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        long bookSalt = seed ^ 0x9E3779B97F4A7C15L;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    cursor.set(x, y, z);
                    BlockState st = level.getBlockState(cursor);
                    if (st.is(Blocks.CHEST)) {
                        RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), cursor,
                            BuiltInLootTables.END_CITY_TREASURE);
                    } else if (st.is(Blocks.CHISELED_BOOKSHELF)
                        && level.getBlockEntity(cursor) instanceof ChiseledBookShelfBlockEntity shelf) {
                        fillLibraryShelf(level, shelf, cursor.immutable(),
                            RandomSource.create(bookSalt ^ cursor.asLong()));
                    }
                }
            }
        }
    }

    /** 每个雕纹书架随机 1~6 本：25% 附魔书、25% 书与笔、50% 普通书；附魔不限，可超原版等级。 */
    private static void fillLibraryShelf(WorldGenLevel level, ChiseledBookShelfBlockEntity shelf, BlockPos pos, RandomSource rnd) {
        RegistryAccess access = level.registryAccess();
        int[] slots = {0, 1, 2, 3, 4, 5};
        for (int i = slots.length - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            int t = slots[i];
            slots[i] = slots[j];
            slots[j] = t;
        }
        int count = 1 + rnd.nextInt(6);
        for (int k = 0; k < count; k++) {
            int roll = rnd.nextInt(100);
            ItemStack stack = roll < 25 ? randomEnchantedBook(access, rnd)
                : roll < 50 ? new ItemStack(Items.WRITABLE_BOOK)
                : new ItemStack(Items.BOOK);
            int slot = slots[k];
            shelf.getItems().set(slot, stack);
            BlockState shelfState = level.getBlockState(pos);
            if (shelfState.is(Blocks.CHISELED_BOOKSHELF)) {
                level.setBlock(pos, shelfState.setValue(ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(slot), true), 2);
            }
        }
    }

    private static ItemStack randomEnchantedBook(RegistryAccess access, RandomSource rnd) {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        Registry<Enchantment> registry = access.lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments.Mutable enchants = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        int want = 1 + rnd.nextInt(3);
        List<Holder<Enchantment>> picked = new ArrayList<>();
        for (int tries = 0; tries < 24 && picked.size() < want; tries++) {
            Holder<Enchantment> holder = registry.getRandom(rnd).orElse(null);
            if (holder == null || picked.contains(holder)) continue;
            picked.add(holder);
            int max = holder.value().getMaxLevel();
            // 等级上限放宽到原版两倍（至少 5 级），即允许超出原版等级
            int lvl = 1 + rnd.nextInt(Math.max(max * 2, 5));
            enchants.set(holder, lvl);
        }
        book.set(DataComponents.STORED_ENCHANTMENTS, enchants.toImmutable());
        return book;
    }

    /**
     * 一栋大房屋：底面 11×13（半宽 W=5 / 半长 L=6），随机 1 层或 2 层，
     * 每层墙高 7，金字塔式紫珀屋顶，1~2 扇末地石大门，玻璃窗，室内随机 0~5 个容器。
     */
    private static void buildCityHouse(WorldGenLevel level, BoundingBox chunkBox, int cx, int floorY,
                                       int cz, RandomSource rnd) {
        final int W = 5, L = 6, H = 7;
        final int floors = 1 + rnd.nextInt(2);  // 1 层或 2 层
        final int doorCount = 1 + rnd.nextInt(2); // 1 扇或 2 扇门
        BlockState stone = Blocks.END_STONE_BRICKS.defaultBlockState();
        BlockState purpur = Blocks.PURPUR_BLOCK.defaultBlockState();
        BlockState pillar = Blocks.PURPUR_PILLAR.defaultBlockState();
        BlockState glass = Blocks.WHITE_STAINED_GLASS.defaultBlockState();
        BlockState slab = Blocks.PURPUR_SLAB.defaultBlockState();
        BlockState lamp = Blocks.END_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN);

        // 地板 2 格厚：替换原有末地石（不高于地面），清掉室内凸起末地石，地面下方 ≤2 格空气也填上
        for (int x = -W; x <= W; x++) {
            for (int z = -L; z <= L; z++) {
                for (int y = 1; y <= 2; y++) {
                    BlockPos p = new BlockPos(cx + x, floorY + y, cz + z);
                    if (chunkBox.isInside(p) && level.getBlockState(p).is(Blocks.END_STONE)) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                set(level, chunkBox, new BlockPos(cx + x, floorY, cz + z), stone);
                set(level, chunkBox, new BlockPos(cx + x, floorY - 1, cz + z), stone);
                for (int d = 2; d <= 3; d++) {
                    BlockPos p = new BlockPos(cx + x, floorY - d, cz + z);
                    if (!chunkBox.isInside(p) || !level.getBlockState(p).isAir()) break;
                    set(level, chunkBox, p, stone);
                }
            }
        }

        int wallTop = floorY + floors * (H + 1);
        int roofY = wallTop + 1;
        // 墙体（二层时有中间楼板）
        for (int y = floorY + 1; y <= wallTop; y++) {
            int floorIdx = (y - floorY - 1) / (H + 1); // 0 一层，1 二层
            int rel = (y - floorY - 1) % (H + 1);
            boolean floorSlab = floors == 2 && floorIdx == 1 && rel == 0;
            for (int x = -W; x <= W; x++) {
                for (int z = -L; z <= L; z++) {
                    boolean edgeX = Math.abs(x) == W;
                    boolean edgeZ = Math.abs(z) == L;
                    if (!edgeX && !edgeZ) {
                        if (floorSlab) set(level, chunkBox, new BlockPos(cx + x, y, cz + z), purpur);
                        continue;
                    }
                    if (floorSlab) {
                        set(level, chunkBox, new BlockPos(cx + x, y, cz + z), purpur);
                        continue;
                    }
                    boolean corner = edgeX && edgeZ;
                    boolean door = floorIdx == 0 && edgeZ && z == L && rel <= 2
                        && (x == 0 || x == 1 || (doorCount == 2 && (x == -1 || x == 2)));
                    if (door) continue;
                    boolean window = !corner && (rel == 3 || rel == 4)
                        && Math.floorMod(edgeZ ? x : z, 4) == 0;
                    BlockState state = corner ? pillar
                        : window ? glass
                        : ((Math.abs(x) + Math.abs(z)) & 1) == 0 ? stone : purpur;
                    set(level, chunkBox, new BlockPos(cx + x, y, cz + z), state);
                }
            }
        }
        // 末地石大门：每扇 3 高 × 2 宽。单扇为 RIGHT 铰链；两扇时紧挨着（左门占 -1,0、右门占 1,2，中间无墙柱），左 LEFT、右 RIGHT，自动配对对称开合
        BlockState gate = EndReverie.END_STONE_GATE_BLOCK.get().defaultBlockState();
        int[] gateAnchors = doorCount == 2 ? new int[]{-1, 2} : new int[]{1};
        DoorHingeSide[] gateHinges = doorCount == 2
            ? new DoorHingeSide[]{DoorHingeSide.LEFT, DoorHingeSide.RIGHT}
            : new DoorHingeSide[]{DoorHingeSide.RIGHT};
        for (int gi = 0; gi < gateAnchors.length; gi++) {
            BlockPos anchor = new BlockPos(cx + gateAnchors[gi], floorY + 1, cz + L);
            DoorHingeSide hinge = gateHinges[gi];
            for (BlockPos p : EndStoneGateBlock.occupiedPositions(anchor, Direction.SOUTH, hinge, 0)) {
                int row = p.getY() - anchor.getY();
                int dx = p.getX() - anchor.getX();
                int dz = p.getZ() - anchor.getZ();
                set(level, chunkBox, p, gate
                    .setValue(EndStoneGateBlock.FACING, Direction.SOUTH)
                    .setValue(EndStoneGateBlock.HINGE, hinge)
                    .setValue(EndStoneGateBlock.SLOT,
                        EndStoneGateBlock.encodeSlot(row, dx, dz)));
            }
        }
        // 梯子：两层时靠西墙内侧连通二层
        if (floors == 2) {
            int floor2 = floorY + H + 1;
            BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST);
            for (int y = floorY + 1; y <= floor2 + 1; y++) {
                set(level, chunkBox, new BlockPos(cx - W + 1, y, cz - L + 1), ladder);
            }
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
        set(level, chunkBox, new BlockPos(cx, roofY - 1, cz), lamp);
        // 门口台阶
        int[] stepOffsets = doorCount == 2 ? new int[]{-1, 2} : new int[]{0};
        for (int sx : stepOffsets) {
            set(level, chunkBox, new BlockPos(cx + sx, floorY, cz + L + 1), stone);
            set(level, chunkBox, new BlockPos(cx + sx, floorY - 1, cz + L + 1), stone);
        }
        // 室内随机 0~5 个容器：箱子/木桶，最多一个末影箱或潜影盒，位置随机
        placeRandomContainers(level, chunkBox, cx, floorY, cz, W, L, H, floors, rnd);
        // 随机内饰：一层 1~3 件，两层时二层也放 1~2 件
        decorateRoom(level, chunkBox, cx, cz, floorY, W - 1, L - 1, rnd, 1 + rnd.nextInt(3), 1);
        if (floors == 2) {
            decorateRoom(level, chunkBox, cx, cz, floorY + H + 1, W - 1, L - 1, rnd, 1 + rnd.nextInt(2), 1);
        }
    }

    /**
     * 自建大殿：24×24×14 的紫珀宫殿，立在整座末地城最高点上方 4 格，中心取最高片段的水平中心。
     * 四角短柱支撑、末地石砖露台地板、紫珀外墙+立柱+窗洞、阶梯穹顶、内部四柱与末地烛、南侧大门；
     * 内部随机内饰与 1~3 个战利品容器。只写当前区块内的方块，各区块结果一致。
     */
    private void buildCustomPalace(WorldGenLevel level, BoundingBox chunkBox) {
        if (customPalace == null) return;
        int cx = customPalace.getX(), cz = customPalace.getZ(), baseY = customPalace.getY();
        RandomSource rnd = RandomSource.create(seed ^ 0x50414C4143454C4CL ^ customPalace.asLong());
        final int w = 12, h = 14;
        BlockState purpur = Blocks.PURPUR_BLOCK.defaultBlockState();
        BlockState pillar = Blocks.PURPUR_PILLAR.defaultBlockState();
        BlockState brick = Blocks.END_STONE_BRICKS.defaultBlockState();
        BlockState slab = Blocks.PURPUR_SLAB.defaultBlockState();
        BlockState rod = Blocks.END_ROD.defaultBlockState();
        // 四角支撑短柱（3 格高）
        for (int sx : new int[]{-9, 9}) {
            for (int sz : new int[]{-9, 9}) {
                for (int y = baseY - 3; y < baseY; y++) {
                    set(level, chunkBox, new BlockPos(cx + sx, y, cz + sz), pillar);
                }
            }
        }
        // 地板与露台边
        for (int dx = -w - 2; dx <= w + 2; dx++) {
            for (int dz = -w - 2; dz <= w + 2; dz++) {
                set(level, chunkBox, new BlockPos(cx + dx, baseY, cz + dz), brick);
                if (Math.abs(dx) == w + 2 || Math.abs(dz) == w + 2) {
                    set(level, chunkBox, new BlockPos(cx + dx, baseY + 1, cz + dz), slab);
                }
            }
        }
        // 外墙、立柱、窗洞；南侧（z=-w）开门
        for (int y = baseY + 1; y <= baseY + h; y++) {
            for (int dx = -w; dx <= w; dx++) {
                for (int dz = -w; dz <= w; dz++) {
                    boolean edgeX = Math.abs(dx) == w;
                    boolean edgeZ = Math.abs(dz) == w;
                    if (!edgeX && !edgeZ) continue;
                    boolean corner = edgeX && edgeZ;
                    boolean pilaster = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                    boolean door = dz == -w && Math.abs(dx) <= 2 && y <= baseY + 5;
                    boolean window = !corner && !pilaster && ((y - baseY) % 5 == 2 || (y - baseY) % 5 == 3);
                    BlockState state = door || window ? Blocks.AIR.defaultBlockState()
                        : (corner || pilaster ? pillar : purpur);
                    set(level, chunkBox, new BlockPos(cx + dx, y, cz + dz), state);
                }
            }
        }
        // 屋顶与阶梯式穹顶
        for (int dx = -w - 1; dx <= w + 1; dx++) {
            for (int dz = -w - 1; dz <= w + 1; dz++) {
                set(level, chunkBox, new BlockPos(cx + dx, baseY + h + 1, cz + dz), purpur);
            }
        }
        for (int layer = 0; layer < 4; layer++) {
            int r = w - 2 - layer * 3;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) == r || Math.abs(dz) == r || layer == 3) {
                        set(level, chunkBox, new BlockPos(cx + dx, baseY + h + 2 + layer, cz + dz),
                            layer == 3 ? Blocks.PURPUR_PILLAR.defaultBlockState() : purpur);
                    }
                }
            }
        }
        // 内部四柱与柱顶末地烛
        for (int px : new int[]{-5, 5}) {
            for (int pz : new int[]{-5, 5}) {
                for (int y = baseY + 1; y < baseY + h; y++) {
                    set(level, chunkBox, new BlockPos(cx + px, y, cz + pz), pillar);
                }
                set(level, chunkBox, new BlockPos(cx + px, baseY + h, cz + pz), rod);
            }
        }
        // 随机内饰与容器
        decorateRoom(level, chunkBox, cx, cz, baseY, w - 1, w - 1, rnd, 2 + rnd.nextInt(3), -1);
        placePalaceContainers(level, chunkBox, cx, cz, baseY, w - 1, rnd, 1 + rnd.nextInt(3));
    }

    /** 大殿内随机 1~3 个容器：箱子/木桶/末影箱，箱子与木桶挂末地城战利品表。 */
    private static void placePalaceContainers(WorldGenLevel level, BoundingBox chunkBox,
                                              int cx, int cz, int floorTop, int half, RandomSource rnd, int total) {
        for (int i = 0; i < total; i++) {
            int rx = rnd.nextInt(2 * half - 2) - (half - 2);
            int rz = rnd.nextInt(2 * half - 2) - (half - 2);
            int kind = rnd.nextInt(4);
            int dir = rnd.nextInt(4);
            // 避开南门内侧通道
            if (rz <= -half + 2 && rx >= -2 && rx <= 2) continue;
            BlockPos pos = new BlockPos(cx + rx, floorTop + 1, cz + rz);
            if (!freeFloor(level, chunkBox, pos)) continue;
            boolean special = kind == 3;
            BlockState st = special ? Blocks.ENDER_CHEST.defaultBlockState()
                : kind == 0 ? Blocks.CHEST.defaultBlockState()
                : Blocks.BARREL.defaultBlockState();
            if (!special && st.hasProperty(DirectionalBlock.FACING)) {
                st = st.setValue(DirectionalBlock.FACING, Direction.from2DDataValue(dir));
            }
            level.setBlock(pos, st, 3);
            if (!special) {
                RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos,
                    BuiltInLootTables.END_CITY_TREASURE);
            }
        }
    }

    /** 目标格为空且脚下是可站立的实心方块（且在本区块内，避免跨区块读写）。 */
    private static boolean freeFloor(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos) {
        if (!chunkBox.isInside(pos) || !chunkBox.isInside(pos.above())) return false;
        if (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) return false;
        BlockState below = level.getBlockState(pos.below());
        return !below.isAir() && below.getFluidState().isEmpty() && !below.canBeReplaced();
    }

    /** 室内花盆：目前只放空花盆（绯红菌/诡异菌花盆已换掉），后续会加更多新花。 */
    private static Block randomPotted(int v) {
        return switch (Math.floorMod(v, 5)) {
            case 0 -> Blocks.FLOWER_POT;
            case 1 -> Blocks.FLOWER_POT;
            case 2 -> Blocks.POTTED_DEAD_BUSH;
            case 3 -> Blocks.POTTED_FERN;
            default -> Blocks.POTTED_BLUE_ORCHID;
        };
    }

    /**
     * 室内随机内饰：地毯、末地烛、花盆、紫珀小桌、书架、酿造台、紫珀矮凳。
     * floorTop 是地板方块所在的 y（装饰放在 floorTop+1）；doorZ：门在南墙为 +1、北墙为 -1，避开门口通道。
     * 随机数在本函数内按固定顺序消费、且不随区块跳过而改变，保证各区块写入结果一致。
     */
    private static void decorateRoom(WorldGenLevel level, BoundingBox chunkBox,
                                     int cx, int cz, int floorTop, int halfW, int halfL,
                                     RandomSource rnd, int count, int doorZ) {
        for (int i = 0; i < count; i++) {
            int kind = rnd.nextInt(7);
            int rx = rnd.nextInt(2 * halfW + 1) - halfW;
            int rz = rnd.nextInt(2 * halfL + 1) - halfL;
            int ext = rnd.nextInt(3);
            int ext2 = rnd.nextInt(4);
            if (doorZ < 0 && rz <= -halfL + 1 && rx >= -2 && rx <= 3) continue;
            if (doorZ > 0 && rz >= halfL - 1 && rx >= -2 && rx <= 3) continue;
            BlockPos pos = new BlockPos(cx + rx, floorTop + 1, cz + rz);
            switch (kind) {
                case 0 -> { // 地毯 1~2 格
                    BlockState carpet = (ext % 3 == 0 ? Blocks.MAGENTA_CARPET
                        : ext % 3 == 1 ? Blocks.PURPLE_CARPET : Blocks.WHITE_CARPET).defaultBlockState();
                    if (freeFloor(level, chunkBox, pos)) {
                        level.setBlock(pos, carpet, 3);
                        int dx = (ext2 & 1) == 0 ? ((ext2 & 2) == 0 ? 1 : -1) : 0;
                        int dz = (ext2 & 1) == 0 ? 0 : ((ext2 & 2) == 0 ? 1 : -1);
                        BlockPos pos2 = pos.offset(dx, 0, dz);
                        if (freeFloor(level, chunkBox, pos2)) level.setBlock(pos2, carpet, 3);
                    }
                }
                case 1 -> { // 末地烛
                    if (freeFloor(level, chunkBox, pos)) {
                        level.setBlock(pos, Blocks.END_ROD.defaultBlockState(), 3);
                    }
                }
                case 2 -> { // 花盆
                    if (freeFloor(level, chunkBox, pos)) {
                        level.setBlock(pos, randomPotted(ext).defaultBlockState(), 3);
                    }
                }
                case 3 -> { // 紫珀小桌：两张台阶 + 桌面摆件
                    BlockPos p2 = pos.offset(1, 0, 0);
                    if (freeFloor(level, chunkBox, pos) && freeFloor(level, chunkBox, p2)
                        && chunkBox.isInside(pos.above()) && level.isEmptyBlock(pos.above())
                        && chunkBox.isInside(p2.above()) && level.isEmptyBlock(p2.above())) {
                        level.setBlock(pos, Blocks.PURPUR_SLAB.defaultBlockState(), 3);
                        level.setBlock(p2, Blocks.PURPUR_SLAB.defaultBlockState(), 3);
                        level.setBlock(pos.above(), (ext & 1) == 0 ? Blocks.END_ROD.defaultBlockState()
                            : randomPotted(ext2).defaultBlockState(), 3);
                    }
                }
                case 4 -> { // 书架 1~2 格高
                    if (freeFloor(level, chunkBox, pos)
                        && chunkBox.isInside(pos.above()) && level.isEmptyBlock(pos.above())) {
                        level.setBlock(pos, Blocks.BOOKSHELF.defaultBlockState(), 3);
                        if ((ext & 1) == 0) level.setBlock(pos.above(), Blocks.BOOKSHELF.defaultBlockState(), 3);
                    }
                }
                case 5 -> { // 酿造台
                    if (freeFloor(level, chunkBox, pos)) {
                        level.setBlock(pos, Blocks.BREWING_STAND.defaultBlockState(), 3);
                    }
                }
                default -> { // 紫珀柱矮凳
                    if (freeFloor(level, chunkBox, pos)) {
                        level.setBlock(pos, Blocks.PURPUR_PILLAR.defaultBlockState(), 3);
                        if ((ext & 1) == 0 && chunkBox.isInside(pos.above()) && level.isEmptyBlock(pos.above())) {
                            level.setBlock(pos.above(), Blocks.PURPUR_SLAB.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
    }

    private static void placeRandomContainers(WorldGenLevel level, BoundingBox chunkBox,
                                              int cx, int floorY, int cz,
                                              int W, int L, int H, int floors, RandomSource rnd) {
        int total = rnd.nextInt(6); // 0~5 个
        boolean special = total > 0 && rnd.nextInt(4) == 0;
        BlockState specialState = rnd.nextBoolean()
            ? Blocks.ENDER_CHEST.defaultBlockState() : Blocks.SHULKER_BOX.defaultBlockState();
        for (int i = 0; i < total; i++) {
            BlockState base = (special && i == total - 1) ? specialState
                : rnd.nextBoolean() ? Blocks.CHEST.defaultBlockState() : Blocks.BARREL.defaultBlockState();
            Direction facing = Direction.from2DDataValue(rnd.nextInt(4));
            BlockState state = base.hasProperty(DirectionalBlock.FACING)
                ? base.setValue(DirectionalBlock.FACING, facing) : base;
            boolean loot = !base.is(Blocks.ENDER_CHEST) && !base.is(Blocks.SHULKER_BOX);
            for (int attempt = 0; attempt < 24; attempt++) {
                int ry = floorY + 1 + (floors == 2 && rnd.nextBoolean() ? H + 1 : 0);
                int rx = rnd.nextInt(2 * W - 3) - (W - 2);
                int rz = rnd.nextInt(2 * L - 3) - (L - 2);
                BlockPos pos = new BlockPos(cx + rx, ry, cz + rz);
                if (!chunkBox.isInside(pos) || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) continue;
                BlockState below = level.getBlockState(pos.below());
                if (below.isAir() || below.is(Blocks.LADDER)) continue;
                level.setBlock(pos, state, 3);
                if (loot) {
                    RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos,
                        BuiltInLootTables.END_CITY_TREASURE);
                }
                break;
            }
        }
    }
}
