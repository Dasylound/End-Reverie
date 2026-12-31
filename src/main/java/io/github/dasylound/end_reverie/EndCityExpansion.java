package io.github.dasylound.end_reverie;

import io.github.dasylound.end_reverie.accessor.StructureTemplateAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 模仿原版的末地城扩建：不动原版已生成的建筑，按原版 EndCityPieces 的模板拼接规则，
 * 从末地城最高片段继续接一座原版「宽塔」(fat_tower) 作为更大的上层大殿，
 * 并沿用原版桥 / 塔递归向外扩展。
 * 新生成的模板里 Chest 标记由原版 EndCityPiece 自动塞入 END_CITY_TREASURY 战利品。
 */
public final class EndCityExpansion {
    private static final int MAX_DEPTH = 8;
    /** 末地最高可建 y=255，扩建片段顶面超过该高度就不再生成，避免塔楼/大殿顶到限高被截断。 */
    private static final int MAX_CITY_Y = 240;
    /** 自建大殿的出现概率倒数（1/4）；其余情况走原版宽塔模板扩建。 */
    private static final int CUSTOM_PALACE_CHANCE = 4;
    /** 自建大殿自身高度（地板到穹顶最高处）。 */
    public static final int CUSTOM_PALACE_HEIGHT = 20;
    /** 跨批最小间距：不同批次的实心方块之间至少留 1 格空气，不贴着建。 */
    private static final int CLEARANCE = 1;
    /** 原版 TOWER_BRIDGES：普通塔的四个桥接口。 */
    private static final List<Tuple<Rotation, BlockPos>> TOWER_BRIDGES = List.of(
        new Tuple<>(Rotation.NONE, new BlockPos(1, -1, 0)),
        new Tuple<>(Rotation.CLOCKWISE_90, new BlockPos(6, -1, 1)),
        new Tuple<>(Rotation.COUNTERCLOCKWISE_90, new BlockPos(0, -1, 5)),
        new Tuple<>(Rotation.CLOCKWISE_180, new BlockPos(5, -1, 6)));
    /** 原版 FAT_TOWER_BRIDGES：宽塔的四个桥接口。 */
    private static final List<Tuple<Rotation, BlockPos>> FAT_TOWER_BRIDGES = List.of(
        new Tuple<>(Rotation.NONE, new BlockPos(4, -1, 0)),
        new Tuple<>(Rotation.CLOCKWISE_90, new BlockPos(12, -1, 4)),
        new Tuple<>(Rotation.COUNTERCLOCKWISE_90, new BlockPos(0, -1, 8)),
        new Tuple<>(Rotation.CLOCKWISE_180, new BlockPos(8, -1, 12)));

    private EndCityExpansion() {}

    /** 扩建结果：宽塔大殿包围盒 + 大殿内额外战利品容器候选点（[0]=木桶，[1][2]=箱子）；或自建大殿中心与基座高度。 */
    public static final class ExpansionResult {
        public final BoundingBox palaceBox;
        public final BlockPos[] lootSpots;
        /** 自建大殿的水平中心（x,z）与基座 y；null 表示本城走宽塔模板扩建。 */
        public final BlockPos customPalace;

        ExpansionResult(BoundingBox palaceBox, BlockPos[] lootSpots, BlockPos customPalace) {
            this.palaceBox = palaceBox;
            this.lootSpots = lootSpots;
            this.customPalace = customPalace;
        }
    }

    private interface Generator {
        boolean generate(StructureTemplateManager mgr, int depth, EndCityPieces.EndCityPiece parent,
                         List<StructurePiece> out, RandomSource random, SolidCache cache);
    }

    private static final Generator BRIDGE_GEN = EndCityExpansion::bridge;
    private static final Generator TOWER_GEN = EndCityExpansion::tower;

    /**
     * 在已有的原版末地城片段列表上继续扩建，成功返回大殿信息（新片段已追加进 pieces），
     * 失败（碰撞/无可用接口）返回 null。
     */
    public static ExpansionResult expand(List<StructurePiece> pieces, StructureTemplateManager mgr, RandomSource random) {
        List<EndCityPieces.EndCityPiece> candidates = new ArrayList<>();
        for (StructurePiece p : pieces) {
            if (p instanceof EndCityPieces.EndCityPiece ep) candidates.add(ep);
        }
        // 从最高的片段开始尝试接宽塔，被其他建筑挡住就换次高的
        candidates.sort((a, b) -> Integer.compare(b.getBoundingBox().maxY(), a.getBoundingBox().maxY()));
        // 小概率改走自建大殿：立在整座末地城最高处之上；放不下（超限高）则退回宽塔
        if (!candidates.isEmpty() && random.nextInt(CUSTOM_PALACE_CHANCE) == 0) {
            ExpansionResult palace = tryCustomPalace(pieces, candidates.get(0));
            if (palace != null) return palace;
        }
        SolidCache cache = new SolidCache(pieces);
        for (EndCityPieces.EndCityPiece parent : candidates) {
            List<StructurePiece> out = new ArrayList<>();
            List<BoundingBox> middleBoxes = new ArrayList<>();
            BoundingBox palace = fatTower(mgr, parent, out, middleBoxes, random, cache);
            if (palace == null) continue;
            if (!commit(out, pieces, parent, random, cache)) continue;
            return new ExpansionResult(palace, pickLootSpots(palace, middleBoxes), null);
        }
        return null;
    }

    /** 自建大殿：放在整座城的最高点上方 4 格，中心取最高片段的水平中心；会顶到限高就返回 null。 */
    private static ExpansionResult tryCustomPalace(List<StructurePiece> pieces, EndCityPieces.EndCityPiece top) {
        int maxY = 0;
        for (StructurePiece p : pieces) maxY = Math.max(maxY, p.getBoundingBox().maxY());
        int baseY = maxY + 4;
        if (baseY + CUSTOM_PALACE_HEIGHT > MAX_CITY_Y) return null;
        BoundingBox bb = top.getBoundingBox();
        int cx = (bb.minX() + bb.maxX()) / 2;
        int cz = (bb.minZ() + bb.maxZ()) / 2;
        return new ExpansionResult(null, new BlockPos[0], new BlockPos(cx, baseY, cz));
    }

    private static BlockPos[] pickLootSpots(BoundingBox palace, List<BoundingBox> middleBoxes) {
        BlockPos[] spots = new BlockPos[3];
        if (middleBoxes.isEmpty()) return spots;
        BoundingBox m0 = middleBoxes.get(0);
        int cx = (m0.minX() + m0.maxX()) / 2;
        int cz = (m0.minZ() + m0.maxZ()) / 2;
        spots[0] = new BlockPos(cx, m0.minY() + 2, cz);        // 木桶
        spots[1] = new BlockPos(cx + 2, m0.minY() + 2, cz + 2); // 箱子
        if (middleBoxes.size() > 1) {
            BoundingBox m1 = middleBoxes.get(1);
            spots[2] = new BlockPos((m1.minX() + m1.maxX()) / 2, m1.minY() + 2, (m1.minZ() + m1.maxZ()) / 2);
        } else {
            spots[2] = new BlockPos(cx - 2, m0.minY() + 2, cz - 2);
        }
        return spots;
    }

    private static EndCityPieces.EndCityPiece addPiece(StructureTemplateManager mgr,
                                                       EndCityPieces.EndCityPiece parent, BlockPos offset,
                                                       String template, Rotation rotation, boolean overwrite,
                                                       List<StructurePiece> out) {
        EndCityPieces.EndCityPiece piece = new EndCityPieces.EndCityPiece(
            mgr, template, parent.templatePosition(), rotation, overwrite);
        BlockPos pos = parent.template().calculateConnectedPosition(
            parent.placeSettings(), offset, piece.placeSettings(), BlockPos.ZERO);
        piece.move(pos.getX(), pos.getY(), pos.getZ());
        out.add(piece);
        return piece;
    }

    private static boolean recursiveChildren(StructureTemplateManager mgr, Generator gen, int depth,
                                            EndCityPieces.EndCityPiece parent, List<StructurePiece> pieces,
                                            RandomSource random, SolidCache cache) {
        if (depth > MAX_DEPTH) return false;
        List<StructurePiece> list = new ArrayList<>();
        if (gen.generate(mgr, depth, parent, list, random, cache)) {
            return commit(list, pieces, parent, random, cache);
        }
        return false;
    }

    /**
     * 跨批碰撞：允许包围盒交错，按真实方块坐标并加 1 格间距判冲突；
     * 同批（genDepth 相同，模板接口处）沿用原版允许重叠。
     */
    private static boolean commit(List<StructurePiece> out, List<StructurePiece> pieces,
                                  EndCityPieces.EndCityPiece parent, RandomSource random,
                                  SolidCache cache) {
        boolean collide = false;
        for (StructurePiece p : out) {
            for (StructurePiece c : pieces) {
                if (c.getGenDepth() == parent.getGenDepth()) continue;
                if (cache.overlaps(p, c)) {
                    collide = true;
                    break;
                }
            }
            if (collide) break;
        }
        if (collide) return false;
        for (StructurePiece p : out) {
            if (p.getBoundingBox().maxY() > MAX_CITY_Y) return false;
        }
        int depth = random.nextInt();
        for (StructurePiece p : out) p.setGenDepth(depth);
        pieces.addAll(out);
        return true;
    }

    /** 收集模板实际放置的非空气方块世界坐标，用于「只查真实方块不重叠」。 */
    private static Set<BlockPos> solidBlocks(TemplateStructurePiece piece) {
        StructureTemplate template = piece.template();
        StructurePlaceSettings settings = piece.placeSettings();
        List<StructureTemplate.Palette> palettes = ((StructureTemplateAccessor) template).endReverie$getPalettes();
        if (palettes == null || palettes.isEmpty()) return Set.of();
        StructureTemplate.Palette palette = settings.getRandomPalette(palettes, piece.templatePosition());
        BlockPos origin = piece.templatePosition();
        Set<BlockPos> blocks = new HashSet<>();
        for (StructureTemplate.StructureBlockInfo info : palette.blocks()) {
            if (info.state().isAir() || info.state().is(Blocks.STRUCTURE_BLOCK)) continue;
            blocks.add(origin.offset(StructureTemplate.calculateRelativePosition(settings, info.pos())));
        }
        return blocks;
    }

    private static final class SolidCache {
        private final Map<StructurePiece, Set<BlockPos>> cache = new IdentityHashMap<>();
        /** 沿用原版限制：整座末地城最多生成一艘末地船。 */
        boolean shipCreated;

        SolidCache(List<StructurePiece> pieces) {
            for (StructurePiece p : pieces) solidOf(p);
        }

        private Set<BlockPos> solidOf(StructurePiece p) {
            if (p instanceof TemplateStructurePiece tp) {
                Set<BlockPos> existing = cache.get(p);
                if (existing == null) {
                    existing = solidBlocks(tp);
                    cache.put(p, existing);
                }
                return existing;
            }
            return null;
        }

        boolean overlaps(StructurePiece a, StructurePiece b) {
            BoundingBox ba = a.getBoundingBox();
            BoundingBox bb = b.getBoundingBox();
            if (ba.minX() - CLEARANCE > bb.maxX() || bb.minX() - CLEARANCE > ba.maxX()
                || ba.minY() - CLEARANCE > bb.maxY() || bb.minY() - CLEARANCE > ba.maxY()
                || ba.minZ() - CLEARANCE > bb.maxZ() || bb.minZ() - CLEARANCE > ba.maxZ()) return false;
            Set<BlockPos> sa = solidOf(a);
            Set<BlockPos> sb = solidOf(b);
            if (sa == null || sb == null) return true;
            Set<BlockPos> small = sa.size() <= sb.size() ? sa : sb;
            Set<BlockPos> large = small == sa ? sb : sa;
            for (BlockPos pos : small) {
                for (int dx = -CLEARANCE; dx <= CLEARANCE; dx++) {
                    for (int dy = -CLEARANCE; dy <= CLEARANCE; dy++) {
                        for (int dz = -CLEARANCE; dz <= CLEARANCE; dz++) {
                            if (large.contains(pos.offset(dx, dy, dz))) return true;
                        }
                    }
                }
            }
            return false;
        }
    }

    /** 原版 FAT_TOWER_GENERATOR：宽塔底座 + 1~3 层塔身 + 顶盖，层间随机伸桥并递归原版塔群。 */
    private static BoundingBox fatTower(StructureTemplateManager mgr, EndCityPieces.EndCityPiece parent,
                                        List<StructurePiece> out, List<BoundingBox> middleBoxes,
                                        RandomSource random, SolidCache cache) {
        Rotation rotation = parent.getRotation();
        EndCityPieces.EndCityPiece piece = addPiece(mgr, parent, new BlockPos(-3, 4, -3), "fat_tower_base", rotation, true, out);
        BoundingBox palace = piece.getBoundingBox();
        piece = addPiece(mgr, piece, new BlockPos(0, 4, 0), "fat_tower_middle", rotation, true, out);
        palace = merge(palace, piece.getBoundingBox());
        middleBoxes.add(piece.getBoundingBox());
        for (int i = 0; i < 2 && random.nextInt(4) != 0; i++) {
            piece = addPiece(mgr, piece, new BlockPos(0, 8, 0), "fat_tower_middle", rotation, true, out);
            palace = merge(palace, piece.getBoundingBox());
            middleBoxes.add(piece.getBoundingBox());
            for (Tuple<Rotation, BlockPos> t : FAT_TOWER_BRIDGES) {
                if (random.nextInt(10) < 6) {
                    EndCityPieces.EndCityPiece end = addPiece(mgr, piece, t.getB(), "bridge_end",
                        rotation.getRotated(t.getA()), true, out);
                    recursiveChildren(mgr, BRIDGE_GEN, 2, end, out, random, cache);
                }
            }
        }
        piece = addPiece(mgr, piece, new BlockPos(-2, 8, -2), "fat_tower_top", rotation, true, out);
        palace = merge(palace, piece.getBoundingBox());
        return palace;
    }

    /** 原版 TOWER_GENERATOR：塔座 + 若干塔身 + 塔顶，随机伸桥递归。 */
    private static boolean tower(StructureTemplateManager mgr, int depth, EndCityPieces.EndCityPiece parent,
                                 List<StructurePiece> out, RandomSource random, SolidCache cache) {
        Rotation rotation = parent.getRotation();
        EndCityPieces.EndCityPiece piece = addPiece(mgr, parent,
            new BlockPos(3 + random.nextInt(2), -3, 3 + random.nextInt(2)), "tower_base", rotation, true, out);
        piece = addPiece(mgr, piece, new BlockPos(0, 7, 0), "tower_piece", rotation, true, out);
        EndCityPieces.EndCityPiece branch = random.nextInt(3) == 0 ? piece : null;
        int i = 1 + random.nextInt(4);
        for (int j = 0; j < i; j++) {
            piece = addPiece(mgr, piece, new BlockPos(0, 4, 0), "tower_piece", rotation, true, out);
            if (j < i - 1 && random.nextBoolean()) branch = piece;
        }
        if (branch != null) {
            for (Tuple<Rotation, BlockPos> t : TOWER_BRIDGES) {
                if (random.nextBoolean()) {
                    EndCityPieces.EndCityPiece end = addPiece(mgr, branch, t.getB(), "bridge_end",
                        rotation.getRotated(t.getA()), true, out);
                    recursiveChildren(mgr, BRIDGE_GEN, depth + 1, end, out, random, cache);
                }
            }
            piece = addPiece(mgr, piece, new BlockPos(-1, 4, -1), "tower_top", rotation, true, out);
        } else {
            if (depth < MAX_DEPTH - 1) return recursiveChildren(mgr, TOWER_GEN, depth + 1, piece, out, random, cache);
            piece = addPiece(mgr, piece, new BlockPos(-1, 4, -1), "tower_top", rotation, true, out);
        }
        return true;
    }

    /** 原版 TOWER_BRIDGE_GENERATOR：桥段与台阶，末端按原版限制概率生成末地船或接原版塔。 */
    private static boolean bridge(StructureTemplateManager mgr, int depth, EndCityPieces.EndCityPiece parent,
                                  List<StructurePiece> out, RandomSource random, SolidCache cache) {
        Rotation rotation = parent.getRotation();
        int i = random.nextInt(7) + 1;
        EndCityPieces.EndCityPiece piece = addPiece(mgr, parent, new BlockPos(0, 0, -4), "bridge_piece", rotation, true, out);
        piece.setGenDepth(-1);
        int j = 0;
        for (int k = 0; k < i; k++) {
            if (random.nextBoolean()) {
                piece = addPiece(mgr, piece, new BlockPos(0, j, -4), "bridge_piece", rotation, true, out);
                j = 0;
            } else {
                if (random.nextBoolean()) {
                    piece = addPiece(mgr, piece, new BlockPos(0, j, -4), "bridge_steep_stairs", rotation, true, out);
                } else {
                    piece = addPiece(mgr, piece, new BlockPos(0, j, -8), "bridge_gentle_stairs", rotation, true, out);
                }
                j = 4;
            }
        }
        // 原版限制：!shipCreated && random.nextInt(10 - depth) == 0 才出末地船，每座城最多一艘
        if (!cache.shipCreated && random.nextInt(Math.max(1, 10 - depth)) == 0) {
            EndCityPieces.EndCityPiece ship = addPiece(mgr, piece,
                new BlockPos(-8 + random.nextInt(8), j, -70 + random.nextInt(10)),
                "ship", rotation, true, out);
            ship.setGenDepth(-1);
            cache.shipCreated = true;
        } else if (depth < MAX_DEPTH) {
            if (!recursiveChildren(mgr, TOWER_GEN, depth + 1, piece, out, random, cache)) return false;
        }
        piece = addPiece(mgr, piece, new BlockPos(4, j, 0), "bridge_end",
            rotation.getRotated(Rotation.CLOCKWISE_180), true, out);
        piece.setGenDepth(-1);
        return true;
    }

    private static BoundingBox merge(BoundingBox a, BoundingBox b) {
        return new BoundingBox(
            Math.min(a.minX(), b.minX()), Math.min(a.minY(), b.minY()), Math.min(a.minZ(), b.minZ()),
            Math.max(a.maxX(), b.maxX()), Math.max(a.maxY(), b.maxY()), Math.max(a.maxZ(), b.maxZ()));
    }
}
