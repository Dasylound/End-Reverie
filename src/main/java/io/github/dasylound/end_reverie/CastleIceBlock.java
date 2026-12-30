package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 永冻冰：冰雪城堡专用的冰方块，外观与物理性质同原版冰（半透明、打滑、可被精准采集），
 * 但 {@link #randomTick} 被置空，不会因为光照强度过高而自然融化成水。
 *
 * <p>新生成的冰雪城堡模板里的原版冰已全部替换成本方块；旧存档中已生成的城堡由
 * {@link CastleIceProtection} 在已加载区块内就地转换。玩家主动破坏时仍沿用原版冰的破坏逻辑。
 */
public class CastleIceBlock extends IceBlock {

    public CastleIceBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // 永冻：不执行原版 IceBlock 的光照融化逻辑
    }
}
