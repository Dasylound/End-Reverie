package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 雪国胜利之剑神龛方块实体：只为渲染器提供稳定且与位置绑定的插剑偏转角度
 * （由坐标哈希确定性生成，服务端/客户端一致，不需要同步或额外存档）。
 */
public class SnowlandVictoryShrineBlockEntity extends BlockEntity {

    public final float yawDeg;
    public final float tiltXDeg;
    public final float tiltZDeg;

    public SnowlandVictoryShrineBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.SNOWLAND_VICTORY_SWORD_SHRINE_BE.get(), pos, state);
        long seed = ((long) pos.getX() * 0x9E3779B97F4A7C15L)
            ^ ((long) pos.getY() * 0xC2B2AE3D27D4EB4FL)
            ^ ((long) pos.getZ() * 0x165667B19E3779F9L);
        this.yawDeg = (rand(seed, 1) - 0.5F) * 160.0F;
        this.tiltXDeg = (rand(seed, 2) - 0.5F) * 10.0F;
        this.tiltZDeg = (rand(seed, 3) - 0.5F) * 18.0F;
    }

    private static float rand(long seed, int salt) {
        long h = seed ^ (salt * 0x9E3779B97F4A7C15L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (float) ((h >>> 11) / (double) (1L << 53));
    }
}
