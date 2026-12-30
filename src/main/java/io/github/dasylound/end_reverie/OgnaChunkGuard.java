package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * 狐猫优化版补丁：海龙（Ogna）生成前检查周围区块是否已加载。
 * 避免首次生成时在服务端主线程强制加载 25 个区块造成卡顿和退出保存缓慢。
 */
public final class OgnaChunkGuard {
    private OgnaChunkGuard() {
    }

    public static boolean areaLoaded(ServerLevel level, BlockPos pos) {
        var chunkSource = level.getChunkSource();
        for (int dx = -32; dx <= 32; dx += 16) {
            for (int dz = -32; dz <= 32; dz += 16) {
                if (!chunkSource.hasChunk((pos.getX() + dx) >> 4, (pos.getZ() + dz) >> 4)) {
                    return false;
                }
            }
        }
        return true;
    }
}
