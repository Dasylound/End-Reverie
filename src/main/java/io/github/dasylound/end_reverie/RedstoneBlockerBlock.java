package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 红石阻断器：放下即生效的无状态方块。
 * 以自身为中心、三个轴各 ±2 格（5×5×5，共 125 格）范围内，
 * 所有红石信号源读到的信号强度都被强制归零，红石回路无法闭合。
 *
 * 实际拦截逻辑在 {@code RedstoneBlockerMixin} 中，本类只作为"范围内是否存在阻断器"的标记。
 */
public class RedstoneBlockerBlock extends Block {
    public static final MapCodec<RedstoneBlockerBlock> CODEC = simpleCodec(RedstoneBlockerBlock::new);

    public RedstoneBlockerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }
}
