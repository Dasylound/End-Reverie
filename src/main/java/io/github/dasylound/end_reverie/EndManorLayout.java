package io.github.dasylound.end_reverie;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 把庄园模块与连通路网「按真实末地地形」落到世界坐标：
 * <ul>
 *   <li>用 {@link ChunkGenerator#getBaseHeight} 采样地形（纯噪声，不依赖区块加载顺序）</li>
 *   <li>每栋建筑取自身占地地形中位数作基底，只做脚下小范围挖高填低，不铺大平台</li>
 *   <li>道路沿连通图逐格跟随地形，节点高度统一，保证所有道路首尾相接、全部互通</li>
 *   <li>高差大处自动成台阶/桥墩/隧道，虚空处架紫珀桥</li>
 * </ul>
 */
public final class EndManorLayout {
    public record Entry(int x, int y, int z, BlockState state) {}

    private static final int RANGE = 126;
    private static final int SIZE = RANGE * 2 + 1;
    private static final int VOID = -999;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState END_STONE = Blocks.END_STONE.defaultBlockState();
    private static final BlockState BRICKS = Blocks.END_STONE_BRICKS.defaultBlockState();
    private static final BlockState PURPUR = Blocks.PURPUR_BLOCK.defaultBlockState();
    private static final BlockState PILLAR = Blocks.PURPUR_PILLAR.defaultBlockState();
    private static final BlockState GLASS = Blocks.PURPLE_STAINED_GLASS.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();

    /** 按「世界种子 + 锚点区块」缓存计算结果：同一个世界、同一个生成点结果完全一致 */
    private record SiteKey(long seed, int chunkX, int chunkZ) {}

    private static final ConcurrentHashMap<SiteKey, Map<Long, List<Entry>>> CACHE = new ConcurrentHashMap<>();

    private EndManorLayout() {}

    /** 采样末地真实地形高度并 gzip 压缩，随结构 NBT 持久化（重载世界后仍按同一地形落地） */
    public static byte[] sampleHeight(int ax, int az, ChunkGenerator gen,
                                      RandomState rs, LevelHeightAccessor la) {
        int minY = la.getMinY() + 1;
        int maxY = la.getMaxY() - 2;
        int[] height = new int[SIZE * SIZE];
        for (int dx = -RANGE; dx <= RANGE; dx++) {
            for (int dz = -RANGE; dz <= RANGE; dz++) {
                int h = gen.getBaseHeight(ax + dx, az + dz, Heightmap.Types.WORLD_SURFACE_WG, la, rs) - 1;
                height[(dx + RANGE) * SIZE + (dz + RANGE)] = h <= minY + 1 ? VOID : Math.min(h, maxY);
            }
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bos))) {
            out.writeInt(minY);
            out.writeInt(maxY);
            for (int h : height) out.writeShort(h);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode manor heightmap", e);
        }
        return bos.toByteArray();
    }

    /** 高度图陆地占比，用于判定生成点是否落在末地陆地而非纯虚空 */
    public static float landRatio(byte[] compressedHeight) {
        int[] height = decode(compressedHeight);
        int land = 0;
        for (int h : height) if (h != VOID) land++;
        return land / (float) height.length;
    }

    private static SiteKey siteKey(int ax, int az, long seed) {
        return new SiteKey(seed, ax >> 4, az >> 4);
    }

    /** 已算好的布局（没有则返回 null），供同一座庄园的其它结构（如灯塔定位标记）免重复采样复用 */
    public static Map<Long, List<Entry>> cached(int ax, int az, long seed) {
        return CACHE.get(siteKey(ax, az, seed));
    }

    public static Map<Long, List<Entry>> getOrBuild(int ax, int az, byte[] compressedHeight, long seed) {
        return CACHE.computeIfAbsent(siteKey(ax, az, seed), k -> build(decode(compressedHeight)));
    }

    private static int[] decode(byte[] data) {
        int[] height = new int[SIZE * SIZE];
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
            in.readInt(); in.readInt(); // minY, maxY
            for (int i = 0; i < height.length; i++) height[i] = in.readShort();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to decode manor heightmap", e);
        }
        return height;
    }

    public static long chunkKey(int cx, int cz) {
        return (((long) cx & 0xFFFFL) << 16) | ((long) cz & 0xFFFFL);
    }

    private static Map<Long, List<Entry>> build(int[] height) {
        int minY = -60;
        int maxY = 316;
        Map<Long, List<Entry>> out = new HashMap<>();
        int[] counter = new int[1];

        // 2) 计算路网节点高度（5×5 中位数抗末地石尖刺）
        Map<Integer, Integer> nodeY = new HashMap<>();
        for (EndManorData.Node n : EndManorData.nodes().values()) {
            int y = medianHeight(height, n.x(), n.z(), 2, -1);
            if (y == VOID) y = medianHeight(height, n.x(), n.z(), 5, -1);
            if (y == VOID) y = medianHeight(height, n.x(), n.z(), 8, -1);
            if (y == VOID) y = 64;
            nodeY.put(n.id(), clamp(y, minY + 4, maxY - 12));
        }

        // 3) 计算各模块基底高度
        Map<String, Integer> baseY = new HashMap<>();
        for (EndManorData.Module m : EndManorData.modules()) {
            int y = medianHeight(height, m.cx(), m.cz(), Math.max(m.w(), m.d()) / 2, -1);
            if (y == VOID) y = 64;
            if (m.pref() == 1) { // 灯塔：尽量站在高处
                int high = percentileHeight(height, m.cx(), m.cz(), Math.max(m.w(), m.d()) / 2, 0.75);
                if (high != VOID) y = Math.max(y, high);
            } else if (m.pref() == 3) { // 码头：靠低处/虚空边缘
                int low = percentileHeight(height, m.cx(), m.cz(), Math.max(m.w(), m.d()) / 2, 0.30);
                if (low != VOID) y = Math.min(y, low);
            }
            baseY.put(m.name(), clamp(y - m.minY(), minY + 6, maxY - 46));
        }

        // 4) 模块脚下小范围整平（只清建筑占地 + 1 格的地形尖刺，垫窄支撑，绝不铺大地基）
        for (EndManorData.Module m : EndManorData.modules()) {
            int by = baseY.get(m.name());
            int x0 = m.cx() - m.w() / 2 - 1, x1 = m.cx() + (m.w() - 1) / 2 + 1;
            int z0 = m.cz() - m.d() / 2 - 1, z1 = m.cz() + (m.d() - 1) / 2 + 1;
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    int g = ground(height, x, z);
                    if (g == VOID) {
                        for (int y = Math.max(minY, by - 10); y < by; y++) put(out, counter, minY, maxY, x, y, z, END_STONE);
                    } else if (g > by - 1) {
                        for (int y = by; y <= Math.min(g, maxY); y++) put(out, counter, minY, maxY, x, y, z, AIR);
                    } else {
                        for (int y = g + 1; y < by; y++) put(out, counter, minY, maxY, x, y, z, END_STONE);
                    }
                }
            }
        }

        // 5) 铺设全连通路网（依地形起伏，端点高度严格等于节点高度）
        //    记录每个路面格的全部路面高度：交叉/相邻路段之后统一挖净空，防止互相掩埋
        Map<Long, List<Integer>> roadY = new HashMap<>();
        for (EndManorData.Edge e : EndManorData.edges()) {
            EndManorData.Node na = EndManorData.nodes().get(e.a());
            EndManorData.Node nb = EndManorData.nodes().get(e.b());
            if (na == null || nb == null) continue;
            int ya = nodeY.get(e.a()), yb = nodeY.get(e.b());
            List<int[]> path = samplePath(na.x(), na.z(), e.wpx(), e.wpz(), nb.x(), nb.z());
            int n = path.size();
            if (n < 2) continue;
            int[] ry = new int[n];
            double[] raw = new double[n];
            for (int i = 0; i < n; i++) {
                double t = i / (double) (n - 1);
                double lin = ya * (1 - t) + yb * t;
                int terr = medianHeight(height, path.get(i)[0], path.get(i)[1], 2, -1);
                if (terr == VOID) terr = (int) Math.round(lin);
                raw[i] = lin * 0.62 + terr * 0.38;
            }
            raw[0] = ya; raw[n - 1] = yb;
            for (int i = 1; i < n; i++) raw[i] = clamp(raw[i], raw[i - 1] - 1, raw[i - 1] + 1);
            raw[n - 1] = yb;
            for (int i = n - 2; i >= 0; i--) raw[i] = clamp(raw[i], raw[i + 1] - 1, raw[i + 1] + 1);
            for (int i = 0; i < n; i++) ry[i] = (int) Math.round(raw[i]);

            int half = e.roadType() == 1 ? 0 : 1;   // 支路 2 格宽，干道 3 格宽
            int outer = half + 1;
            for (int i = 0; i < n; i++) {
                int px = path.get(i)[0], pz = path.get(i)[1], py = ry[i];
                int tx = path.get(Math.min(n - 1, i + 1))[0] - path.get(Math.max(0, i - 1))[0];
                int tz = path.get(Math.min(n - 1, i + 1))[1] - path.get(Math.max(0, i - 1))[1];
                double len = Math.max(1.0, Math.hypot(tx, tz));
                int nx = (int) Math.round(-tz / len), nz = (int) Math.round(tx / len);
                for (int off = -outer; off <= outer; off++) {
                    int x = px + nx * off, z = pz + nz * off;
                    int g = ground(height, x, z);
                    if (Math.abs(off) > half) {
                        // 天桥：高悬处加紫珀桥墩与透明栏板
                        if (e.roadType() == 2 && g < py - 2) {
                            put(out, counter, minY, maxY, x, py + 1, z, GLASS);
                            if (i % 4 == 0) {
                                int bottom = g == VOID ? Math.max(minY, py - 12) : g + 1;
                                for (int y = bottom; y < py; y++) put(out, counter, minY, maxY, x, y, z, PILLAR);
                            }
                        }
                        continue;
                    }
                    if (g != VOID && g > py) {
                        for (int y = py + 1; y <= Math.min(g, maxY); y++) put(out, counter, minY, maxY, x, y, z, AIR);
                    } else if (g < py) {
                        int from = g == VOID ? Math.max(minY, py - 12) : g + 1;
                        for (int y = from; y < py; y++) put(out, counter, minY, maxY, x, y, z, END_STONE);
                    }
                    BlockState surface = (off == 0 && i % 6 == 0) ? PURPUR : BRICKS;
                    put(out, counter, minY, maxY, x, py, z, surface);
                    if (Math.abs(off) <= half) {
                        roadY.computeIfAbsent(((long) (x + RANGE) * SIZE + (z + RANGE)), k -> new ArrayList<>()).add(py);
                    }
                }
                // 每隔一段在路边点一盏灯
                if (e.roadType() == 0 && i % 14 == 7) {
                    int lx = px + nx * (outer + 1), lz = pz + nz * (outer + 1);
                    int g = ground(height, lx, lz);
                    if (g != VOID && Math.abs(g - py) <= 3) {
                        for (int y = Math.min(g, py) + 1; y <= py + 2; y++) put(out, counter, minY, maxY, lx, y, lz, PILLAR);
                        put(out, counter, minY, maxY, lx, py + 3, lz, LANTERN);
                    }
                }
            }
        }

        // 5.5) 全路网统一净空：交叉/相邻路段互相掩埋、地形浅埋 1~2 格导致钻不过去——
        //      对每个路面格保证上方至少 4 格净空（跳过其他路的路面层），穿山深埋段自动封顶
        for (Map.Entry<Long, List<Integer>> rc : roadY.entrySet()) {
            int idx = rc.getKey().intValue();
            int x = idx / SIZE - RANGE, z = idx % SIZE - RANGE;
            List<Integer> ys = rc.getValue();
            int yMin = Integer.MAX_VALUE, yMax = Integer.MIN_VALUE;
            for (int y : ys) {
                yMin = Math.min(yMin, y);
                yMax = Math.max(yMax, y);
            }
            int g = ground(height, x, z);
            for (int y = yMin + 1; y <= yMax + 4; y++) {
                if (ys.contains(y)) continue;
                put(out, counter, minY, maxY, x, y, z, AIR);
            }
            if (g != VOID && g > yMax + 2 && !ys.contains(yMax + 5)) {
                put(out, counter, minY, maxY, x, yMax + 5, z, BRICKS); // 深埋段加隧道顶
            }
        }

        // 6) 最后放建筑本体，保证房屋完整（入口前 2 格保留通道）
        for (EndManorData.Module m : EndManorData.modules()) {
            int by = baseY.get(m.name());
            for (EndManorData.Rel r : m.blocks()) {
                put(out, counter, minY, maxY, m.cx() + r.dx(), by + r.dy(), m.cz() + r.dz(), r.state());
            }
            EndManorData.Node en = EndManorData.nodes().get(m.nodeId());
            if (en != null) {
                // 开口高度对齐路面：路比门口地基高时也要开到路面以上，防止撞墙
                int ny = nodeY.getOrDefault(m.nodeId(), by);
                int topY = Math.max(by, ny) + 3;
                int dx = Integer.compare(en.x(), m.cx()), dz = Integer.compare(en.z(), m.cz());
                for (int s = 1; s <= 2; s++) {
                    for (int t = -1; t <= 1; t++) {
                        int x = m.cx() + dx * (m.w() / 2 + s) + (dx == 0 ? t : 0);
                        int z = m.cz() + dz * (m.d() / 2 + s) + (dz == 0 ? t : 0);
                        for (int y = by + 1; y <= Math.min(topY, maxY); y++) {
                            put(out, counter, minY, maxY, x, y, z, AIR);
                        }
                    }
                }
                // 门口地基若低于路面，垫台阶接上
                for (int s = 1; s <= 2; s++) {
                    for (int t = -1; t <= 1; t++) {
                        int x = m.cx() + dx * (m.w() / 2 + s) + (dx == 0 ? t : 0);
                        int z = m.cz() + dz * (m.d() / 2 + s) + (dz == 0 ? t : 0);
                        int g = ground(height, x, z);
                        int floor = Math.min(by, ny);
                        if (g == VOID || g < floor) {
                            for (int y = Math.max(minY, g == VOID ? floor - 10 : g + 1); y < floor; y++) {
                                put(out, counter, minY, maxY, x, y, z, END_STONE);
                            }
                        }
                    }
                }
            }
        }

        long blocks = counter[0];
        EndReverie.logInfo("末地庄园依地形生成：" + blocks + " 方块，"
            + out.size() + " 个相对区块，节点高度 " + min(nodeY.values()) + "~" + max(nodeY.values()));
        return out;
    }

    private static void put(Map<Long, List<Entry>> out, int[] counter, int minY, int maxY,
                            int x, int y, int z, BlockState st) {
        if (y < minY || y > maxY || Math.abs(x) > RANGE || Math.abs(z) > RANGE) return;
        long key = chunkKey(x >> 4, z >> 4);
        out.computeIfAbsent(key, k -> new ArrayList<>()).add(new Entry(x, y, z, st));
        counter[0]++;
    }

    private static int ground(int[] height, int x, int z) {
        if (x < -RANGE || x > RANGE || z < -RANGE || z > RANGE) return VOID;
        return height[(x + RANGE) * SIZE + (z + RANGE)];
    }

    private static int medianHeight(int[] height, int cx, int cz, int r, int fallback) {
        int[] vals = collect(height, cx, cz, r);
        if (vals.length == 0) return fallback;
        Arrays.sort(vals);
        return vals[vals.length / 2];
    }

    private static int percentileHeight(int[] height, int cx, int cz, int r, double q) {
        int[] vals = collect(height, cx, cz, r);
        if (vals.length == 0) return VOID;
        Arrays.sort(vals);
        return vals[Math.min(vals.length - 1, (int) Math.round((vals.length - 1) * q))];
    }

    private static int[] collect(int[] height, int cx, int cz, int r) {
        int[] buf = new int[(r * 2 + 1) * (r * 2 + 1)];
        int k = 0;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                int g = ground(height, x, z);
                if (g != VOID) buf[k++] = g;
            }
        }
        return Arrays.copyOf(buf, k);
    }

    private static int min(Iterable<Integer> vals) {
        int m = Integer.MAX_VALUE;
        for (int v : vals) m = Math.min(m, v);
        return m == Integer.MAX_VALUE ? 0 : m;
    }

    private static int max(Iterable<Integer> vals) {
        int m = Integer.MIN_VALUE;
        for (int v : vals) m = Math.max(m, v);
        return m == Integer.MIN_VALUE ? 0 : m;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** 把节点→途经点→节点的折线按 1 格步长离散 */
    private static List<int[]> samplePath(int x0, int z0, int[] wpx, int[] wpz, int x1, int z1) {
        List<int[]> pts = new ArrayList<>();
        pts.add(new int[]{x0, z0});
        for (int i = 0; i < wpx.length; i++) pts.add(new int[]{wpx[i], wpz[i]});
        pts.add(new int[]{x1, z1});
        List<int[]> out = new ArrayList<>();
        out.add(new int[]{x0, z0});
        for (int s = 1; s < pts.size(); s++) {
            int[] a = pts.get(s - 1), b = pts.get(s);
            int steps = Math.max(1, Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1])));
            for (int i = 1; i <= steps; i++) {
                int x = (int) Math.round(a[0] + (b[0] - a[0]) * i / (double) steps);
                int z = (int) Math.round(a[1] + (b[1] - a[1]) * i / (double) steps);
                int[] last = out.get(out.size() - 1);
                if (last[0] != x || last[1] != z) out.add(new int[]{x, z});
            }
        }
        return out;
    }
}
