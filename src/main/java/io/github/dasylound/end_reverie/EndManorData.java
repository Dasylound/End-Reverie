package io.github.dasylound.end_reverie;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * 末地庄园 v2 数据：一组独立建筑模块 + 一张全连通路网图。
 * 不含超平坦地基、不含中心末地城（庄园直接嵌入末地地形，围绕自然生成的末地城）。
 *
 * <p>二进制格式（gzip）：
 * <pre>
 * "ENDMANOR" + int32 version(2) + int32 paletteCount + [uint8 len + utf8 id]*
 * int32 moduleCount
 *   [uint8 nameLen + utf8 name + int16 cx,cz + int16 w,minY,d
 *    + uint8 pref + int16 nodeId + int32 reserved + int32 n
 *    + (int16 dx,dy,dz, uint8 pal)*]*
 * int32 nodeCount + [int16 id, int16 x,z, uint8 kind]*
 * int32 edgeCount + [int16 a,b + uint8 roadType + int16 wpCount + (int16 x,z)*]*
 * </pre>
 * 注意：旧读取器把模块头当成 w,d,minY 解析，而导出器实际写的是 w,minY,d
 * （末地嵌入版 minY 恒为 0），导致深度 d 被读成 0、minY 被读成建筑深度；
 * 并且 nodeId 之后、方块数量之前多写了一个保留 int32（当前恒为 18+模块序号），
 * 读取时必须跳过，否则自第一个模块起就整体错位（曾导致 EOFException 使世界生成崩溃）。
 * 所有 x,z 为相对锚点（候选区块左上角）的格偏移；y 为相对模块基底的格偏移，
 * 世界高度由 {@link EndManorLayout} 按末地地形实时计算。
 */
public final class EndManorData {
    /** 结构 start 传播范围上限（±8 区块），导出数据控制在 ±7 区块内 */
    public static final int CHUNK_RADIUS = 8;

    public record Rel(int dx, int dy, int dz, BlockState state) {}
    public record Module(String name, int cx, int cz, int w, int d, int minY,
                         int pref, int nodeId, List<Rel> blocks) {}
    public record Node(int id, int x, int z, int kind) {}
    public record Edge(int a, int b, int roadType, int[] wpx, int[] wpz) {}

    private static volatile Data cache = null;

    private record Data(List<Module> modules, Map<Integer, Node> nodes, List<Edge> edges) {}

    private EndManorData() {}

    public static List<Module> modules() { return get().modules; }
    public static Map<Integer, Node> nodes() { return get().nodes; }
    public static List<Edge> edges() { return get().edges; }

    /** 按名字查模块（如 "lighthouse"），找不到返回 null */
    public static Module module(String name) {
        for (Module m : get().modules) {
            if (m.name().equals(name)) return m;
        }
        return null;
    }

    private static Data get() {
        Data d = cache;
        if (d == null) {
            synchronized (EndManorData.class) {
                d = cache;
                if (d == null) { d = load(); cache = d; }
            }
        }
        return d;
    }

    private static Data load() {
        String path = "/data/end_reverie/end_manor/manor_v2.bin";
        try (InputStream raw = EndManorData.class.getResourceAsStream(path)) {
            if (raw == null) throw new IllegalStateException("Missing manor data: " + path);
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
                byte[] magic = new byte[8];
                in.readFully(magic);
                if (!"ENDMANOR".equals(new String(magic, StandardCharsets.US_ASCII))) {
                    throw new IOException("Bad manor magic");
                }
                int version = in.readInt();
                if (version != 2) throw new IOException("Unsupported manor version: " + version);

                int paletteCount = in.readInt();
                BlockState[] palette = new BlockState[paletteCount];
                for (int i = 0; i < paletteCount; i++) {
                    int len = in.readUnsignedByte();
                    byte[] name = new byte[len];
                    in.readFully(name);
                    Identifier id = Identifier.tryParse(new String(name, StandardCharsets.UTF_8));
                    Block block = id == null ? null : BuiltInRegistries.BLOCK.getValue(id);
                    palette[i] = block == null ? null : block.defaultBlockState();
                }

                int moduleCount = in.readInt();
                List<Module> modules = new ArrayList<>(moduleCount);
                for (int i = 0; i < moduleCount; i++) {
                    int nlen = in.readUnsignedByte();
                    byte[] nb = new byte[nlen];
                    in.readFully(nb);
                    String name = new String(nb, StandardCharsets.UTF_8);
                    int cx = in.readShort(), cz = in.readShort();
                    int w = in.readShort(), minY = in.readShort(), d = in.readShort();
                    int pref = in.readUnsignedByte();
                    int nodeId = in.readShort();
                    int reserved = in.readInt(); // 导出器保留字段（当前恒为 18+模块序号）
                    int count = in.readInt();
                    if (count < 0 || count > 4_000_000) {
                        throw new IOException("Bad block count " + count + " in module " + name);
                    }
                    List<Rel> blocks = new ArrayList<>(Math.min(count, 65536));
                    for (int j = 0; j < count; j++) {
                        int dx = in.readShort(), dy = in.readShort(), dz = in.readShort();
                        int idx = in.readUnsignedByte();
                        BlockState st = idx < palette.length ? palette[idx] : null;
                        if (st != null) blocks.add(new Rel(dx, dy, dz, st));
                    }
                    modules.add(new Module(name, cx, cz, w, d, minY, pref, nodeId, blocks));
                }

                int nodeCount = in.readInt();
                Map<Integer, Node> nodes = new HashMap<>(nodeCount * 2);
                for (int i = 0; i < nodeCount; i++) {
                    int id = in.readShort(), x = in.readShort(), z = in.readShort();
                    int kind = in.readUnsignedByte();
                    nodes.put(id, new Node(id, x, z, kind));
                }

                int edgeCount = in.readInt();
                List<Edge> edges = new ArrayList<>(edgeCount);
                for (int i = 0; i < edgeCount; i++) {
                    int a = in.readShort(), b = in.readShort();
                    int roadType = in.readUnsignedByte();
                    int wpCount = in.readUnsignedShort();
                    int[] wpx = new int[wpCount], wpz = new int[wpCount];
                    for (int j = 0; j < wpCount; j++) {
                        wpx[j] = in.readShort(); wpz[j] = in.readShort();
                    }
                    edges.add(new Edge(a, b, roadType, wpx, wpz));
                }
                EndReverie.logInfo("末地庄园 v2 数据已加载：" + modules.size() + " 模块 / "
                    + nodes.size() + " 路网节点 / " + edges.size() + " 连通道路");
                return new Data(modules, nodes, edges);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load end manor v2 data", e);
        }
    }
}
