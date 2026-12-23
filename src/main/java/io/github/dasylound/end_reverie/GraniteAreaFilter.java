package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

import java.util.stream.Stream;

/**
 * 黑碧玺矿放置过滤：只在周围存在大片花岗岩的位置生成。
 * 水平 ±4、竖直 ±3 范围内花岗岩达到 40 格即视为「大片花岗岩」。
 */
public class GraniteAreaFilter extends PlacementModifier {
    public static final GraniteAreaFilter INSTANCE = new GraniteAreaFilter();
    private static final int RADIUS = 4;
    private static final int VERTICAL = 3;
    private static final int MIN_GRANITE = 40;

    private GraniteAreaFilter() {}

    @Override
    public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
        BlockGetter level = context.getLevel();
        int granite = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dy = -VERTICAL; dy <= VERTICAL; dy++) {
                for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                    cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (level.getBlockState(cursor).is(Blocks.GRANITE) && ++granite >= MIN_GRANITE) {
                        return Stream.of(pos);
                    }
                }
            }
        }
        return Stream.empty();
    }

    @Override
    public PlacementModifierType<?> type() {
        return EndReverie.GRANITE_AREA_FILTER.get();
    }
}
