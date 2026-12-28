package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 黑木：暗绿色树干带少量暗红色纹路。
 * 单独一格黑木放在末地石（或两种绯菌岩）上时具有树苗特性，可随机生长或被骨粉催熟；
 * 长成时会把脚下的绯菌岩变回末地石。
 */
public class BlackwoodLogBlock extends RotatedPillarBlock implements BonemealableBlock {
    public static final MapCodec<BlackwoodLogBlock> CODEC = simpleCodec(BlackwoodLogBlock::new);

    public BlackwoodLogBlock(Properties properties) {
        super(properties);
    }

    @Override public MapCodec<? extends RotatedPillarBlock> codec() { return CODEC; }

    @Override protected boolean isRandomlyTicking(BlockState state) { return true; }

    /** 是否为可充当树苗的那一格黑木：竖直朝向、下方是末地石/绯菌岩、周围 3×3×3 内没有其他黑木。 */
    public static boolean isSapling(BlockState state, LevelReader level, BlockPos pos) {
        if (!state.is(EndReverie.BLACKWOOD_LOG_BLOCK.get())) return false;
        if (state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y) return false;
        if (!BlackwoodTreeFeature.isSoil(level.getBlockState(pos.below()), false)) return false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    if (level.getBlockState(pos.offset(dx, dy, dz)).is(EndReverie.BLACKWOOD_LOG_BLOCK.get())) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(7) == 0 && isSapling(state, level, pos)) {
            BlackwoodTreeFeature.grow(level, pos, random, false);
        }
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return isSapling(state, level, pos);
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        BlackwoodTreeFeature.grow(level, pos, random, false);
    }
}
