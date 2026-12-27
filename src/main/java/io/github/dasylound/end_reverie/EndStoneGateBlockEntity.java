package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 末地石大门的渲染锚点，仅让方块实体渲染器拿到门板状态。 */
public class EndStoneGateBlockEntity extends BlockEntity {
    public EndStoneGateBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.END_STONE_GATE_BE.get(), pos, state);
    }
}
