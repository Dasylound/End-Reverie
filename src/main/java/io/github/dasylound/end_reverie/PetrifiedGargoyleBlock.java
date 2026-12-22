package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * 石化石像鬼方块：仅用于兼容早期存档中已放置的隐形石雕方块，新生成的石像鬼白天
 * 不再放置此方块（隐形实心垫块会顶高实体，造成脚部悬空），改为直接贴地并由玩家
 * 左键破坏 {@link GargoyleEntity} 本体。旧存档残留的方块入夜时由
 * {@link PetrifiedGargoyleBlockEntity#tick} 自动清除。
 */
public class PetrifiedGargoyleBlock extends BaseEntityBlock {
    public static final MapCodec<PetrifiedGargoyleBlock> CODEC = simpleCodec(PetrifiedGargoyleBlock::new);

    public PetrifiedGargoyleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PetrifiedGargoyleBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // 只在服务端跑入夜还原；客户端不需要
        if (level.isClientSide()) return null;
        return createTickerHelper(type, EndReverie.PETRIFIED_GARGOYLE_BE.get(), PetrifiedGargoyleBlockEntity::tick);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // 方块本体不画，交给 BlockEntityRenderer 渲染完整石像（含挖掘裂纹）
        return RenderShape.INVISIBLE;
    }
}
