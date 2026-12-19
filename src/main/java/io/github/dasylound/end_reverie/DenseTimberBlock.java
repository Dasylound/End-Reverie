package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 重实木方块：9 个工作台压实而成，致密、难燃、耐烧。
 */
public class DenseTimberBlock extends Block {
    public DenseTimberBlock(Properties properties) {
        super(properties);
    }

    // 被火烧毁的几率（0~300，越低越难被烧毁，也就是烧得越久）
    // 原版木板是 20，这里降到 8
    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 8;
    }

    // 火向周围蔓延的速度（越低越难蔓延）
    // 原版木板是 5，这里降到 2
    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 2;
    }
}
