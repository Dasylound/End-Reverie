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
 * 石化石像鬼方块：石像鬼白天石化时在其脚底格放置这样一块可被挖掘的隐形石雕方块，
 * 让玩家左键能命中并挖掘（破坏后按 loot table 掉落圆石，石像鬼实体随之永久移除，不复活）。
 * 方块自身不渲染（RenderShape.INVISIBLE），灰石石像外观由同位常驻的
 * {@link GargoyleEntity} / {@link GargoyleRenderer} 以正常实体管线绘制。
 * 若一直未被破坏，入夜时由 {@link PetrifiedGargoyleBlockEntity#tick} 移除方块，
 * 实体恢复幻翼飞行与攻击。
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
