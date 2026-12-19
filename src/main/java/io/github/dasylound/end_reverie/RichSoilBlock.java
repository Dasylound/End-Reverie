package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 良田：继承原版农田，作物产量更高。
 * 干旱后不是变泥土，而是变回普通湿农田。
 */
public class RichSoilBlock extends FarmBlock {
    public RichSoilBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int moisture = state.getValue(MOISTURE);

        if (!isNearWater(state, level, pos) && !level.isRainingAt(pos.above())) {
            if (moisture > 0) {
                // 没水：湿度逐级下降
                level.setBlock(pos, state.setValue(MOISTURE, moisture - 1), 2);
            } else if (!hasCrop(state, level, pos)) {
                // 干到底且上方没作物：变回普通湿农田（不是泥土）
                BlockState farmland = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
                level.setBlockAndUpdate(pos, farmland);
            }
            // 上方有作物时保持良田不退化
        } else if (moisture < MAX_MOISTURE) {
            // 有水：恢复湿度
            level.setBlock(pos, state.setValue(MOISTURE, MAX_MOISTURE), 2);
        }
    }

    // 原版 isNearWater 是私有的，这里复制一份等价判断
    private boolean isNearWater(BlockState state, LevelReader level, BlockPos pos) {
        for (BlockPos blockpos : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 1, 4))) {
            if (state.canBeHydrated(level, pos, level.getFluidState(blockpos), blockpos)) {
                return true;
            }
        }
        return net.minecraftforge.common.FarmlandWaterManager.hasBlockWaterTicket(level, pos);
    }

    // 上方是否是作物（有作物就不退化）
    private boolean hasCrop(BlockState state, LevelReader level, BlockPos pos) {
        BlockState above = level.getBlockState(pos.above());
        return above.getBlock() instanceof net.minecraftforge.common.IPlantable plantable
            && state.canSustainPlant(level, pos, net.minecraft.core.Direction.UP, plantable);
    }
}
