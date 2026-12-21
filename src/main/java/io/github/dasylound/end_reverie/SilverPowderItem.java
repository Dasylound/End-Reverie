package io.github.dasylound.end_reverie;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

/**
 * 银粉物品：可像红石粉一样铺在地上（仅顶面），最大堆叠 16。
 * 放置后为装饰性粉末层，不参与红石导电。
 */
public class SilverPowderItem extends BlockItem {
    public SilverPowderItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** 只允许在方块顶面铺设，侧面/底面右键无效（与红石粉一致）。 */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) {
            return InteractionResult.FAIL;
        }
        return super.useOn(context);
    }
}
