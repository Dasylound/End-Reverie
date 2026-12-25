package io.github.dasylound.end_reverie;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/**
 * 界限之光·执剑之柄：右键插在完整方块上方，不可悬空、不可放在不完整方块上。
 * 插地后用红石粉或银粉右键，有 30% 概率转化为武器「界限之光」。
 */
public class BoundaryLightHiltItem extends BlockItem {
    public BoundaryLightHiltItem(Block block, Properties properties) {
        super(block, properties);
    }
}
