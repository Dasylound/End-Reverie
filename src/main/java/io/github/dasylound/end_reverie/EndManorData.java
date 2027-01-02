package io.github.dasylound.end_reverie;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * 末地庄园方块数据：读取 data/end_reverie/end_manor/manor_v1.bin，
 * 按相对区块预分组，供 {@link EndManorPiece} 逐区块幂等放置。
 *
 * <p>二进制格式：magic "ENDMANOR" + int32 version + int32 paletteCount
 * + [uint8 len + utf8 blockId]* + int32 blockCount
 * + [int16 dx, int16 dy, int16 dz, uint8 paletteIndex]*。
 * 坐标以庄园中心所在区块左上角 (0,0) 为原点，y=0 对应 {@link #BASE_Y}。
 */
public final class EndManorData {
    /** 平台顶面所在世界高度：高于末地高山与末地石尖刺（约 128），避免地形穿插 */
    public static final int BASE_Y = 136;
    /** 相对区块索引范围 ±8（MC 仅把结构 start 传播到 ±8 区块内） */
    public static final int CHUNK_RADIUS = 8;

    public record Entry(int x, int y, int z, BlockState state) {}

    private static volatile Map<Long, List<Entry>> cache = null;

    private EndManorData() {}

    private static long chunkKey(int cx, int cz) {
        return (((long) cx & 0xFFFFL) << 16) | ((long) cz & 0xFFFFL);
    }

    public static List<Entry> chunkBlocks(int relChunkX, int relChunkZ) {
        Map<Long, List<Entry>> map = cache;
        if (map == null) {
            synchronized (EndManorData.class) {
                map = cache;
                if (map == null) {
                    map = load();
                    cache = map;
                }
            }
        }
        return map.getOrDefault(chunkKey(relChunkX, relChunkZ), List.of());
    }

    private static Map<Long, List<Entry>> load() {
        String path = "/data/end_reverie/end_manor/manor_v1.bin";
        try (InputStream raw = EndManorData.class.getResourceAsStream(path)) {
            if (raw == null) throw new IllegalStateException("Missing manor data resource: " + path);
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
                byte[] magic = new byte[8];
                in.readFully(magic);
                if (!"ENDMANOR".equals(new String(magic, java.nio.charset.StandardCharsets.US_ASCII))) {
                    throw new IOException("Bad manor data magic");
                }
                int version = in.readInt();
                if (version != 1) throw new IOException("Unsupported manor data version: " + version);
                int paletteCount = in.readInt();
                BlockState[] palette = new BlockState[paletteCount];
                for (int i = 0; i < paletteCount; i++) {
                    int len = in.readUnsignedByte();
                    byte[] name = new byte[len];
                    in.readFully(name);
                    Identifier id = Identifier.tryParse(new String(name, java.nio.charset.StandardCharsets.UTF_8));
                    Block block = id == null ? null : BuiltInRegistries.BLOCK.getValue(id);
                    palette[i] = block == null ? null : block.defaultBlockState();
                }
                int count = in.readInt();
                Map<Long, List<Entry>> grouped = new HashMap<>();
                for (int i = 0; i < count; i++) {
                    short dx = in.readShort();
                    short dy = in.readShort();
                    short dz = in.readShort();
                    int idx = in.readUnsignedByte();
                    BlockState state = idx < palette.length ? palette[idx] : null;
                    if (state == null) continue;
                    int cx = dx >> 4;
                    int cz = dz >> 4;
                    grouped.computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>())
                        .add(new Entry(dx & 15, dy, dz & 15, state));
                }
                EndReverie.logInfo("末地庄园数据已加载：" + count + " 方块，" + grouped.size() + " 相对区块");
                return grouped;
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load end manor data", e);
        }
    }
}
