package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

/**
 * 红石阻断器范围判定工具。
 *
 * 以每个阻断器为中心、三个轴各 ±2 格（5×5×5，共 125 格）为「阻断区」。
 * 任何落在阻断区内的红石信号读取都被强制归零，使穿过该区域的红石回路断开。
 */
public final class RedstoneBlockerUtil {
    private RedstoneBlockerUtil() {}

    /** 坐标 pos 是否落在任一阻断器的 5×5×5 范围内 */
    public static boolean inRange(BlockGetter level, BlockPos pos) {
        var blocker = EndReverie.REDSTONE_BLOCKER.get();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (level.getBlockState(cursor).is(blocker)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
