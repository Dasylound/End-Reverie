package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 执剑之柄的视觉偏移数据：格内 x/z 随机偏移 + 轻微朝向/倾角偏差。
 * 由坐标确定性生成，保证服务端与客户端渲染一致，不依赖随机同步。
 */
public class BoundaryLightHiltBlockEntity extends BlockEntity {
    public float offsetX;
    public float offsetZ;
    public float yawDeg;
    public float tiltXDeg;
    public float tiltZDeg;

    public BoundaryLightHiltBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.BOUNDARY_LIGHT_HILT_BE.get(), pos, state);
        long seed = ((long) pos.getX() << 42) ^ ((long) pos.getY() << 21) ^ pos.getZ();
        offsetX = (rand(seed, 1) - 0.5F) * 0.30F;  // ±0.15 格
        offsetZ = (rand(seed, 2) - 0.5F) * 0.30F;
        yawDeg = (rand(seed, 3) - 0.5F) * 20.0F;   // ±10°
        tiltXDeg = (rand(seed, 4) - 0.5F) * 6.0F;  // ±3°
        tiltZDeg = (rand(seed, 5) - 0.5F) * 6.0F;
    }

    private static float rand(long seed, int salt) {
        long h = seed ^ (salt * 0x9E3779B97F4A7C15L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (float) ((h >>> 11) / (double) (1L << 53));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putFloat("offsetX", offsetX);
        output.putFloat("offsetZ", offsetZ);
        output.putFloat("yawDeg", yawDeg);
        output.putFloat("tiltXDeg", tiltXDeg);
        output.putFloat("tiltZDeg", tiltZDeg);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        offsetX = input.getFloatOr("offsetX", offsetX);
        offsetZ = input.getFloatOr("offsetZ", offsetZ);
        yawDeg = input.getFloatOr("yawDeg", yawDeg);
        tiltXDeg = input.getFloatOr("tiltXDeg", tiltXDeg);
        tiltZDeg = input.getFloatOr("tiltZDeg", tiltZDeg);
    }
}
