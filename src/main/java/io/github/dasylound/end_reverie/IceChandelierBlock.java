package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 冰晶吊灯：悬挂在冰雪宫殿穹顶/发光天花圆盘下的巨型装饰光源，亮度 15（与荧石相同），
 * 无碰撞，玩家可自由从下方走过。
 *
 * <p>模型为「吊链 + 双层顶冠 + 中央发光冰芯 + 外径约 2.6 格的八角冰环 + 8 枚发光冰晶与垂挂冰凌」，
 * 单方块模型占用 3×3×3 格空间（方块模型允许的 -16..32 范围），比初版（4×10×4 像素）大十余倍；
 * 吊链向上与 {@code minecraft:iron_chain} 锁链对接（见 {@link IcePalaceLighting}）。
 */
public class IceChandelierBlock extends Block {

    /** 交互/描边用外形：覆盖整座吊灯（x/z 约 -0.8~1.8 格，向下垂到锚点下方约 1 格） */
    private static final VoxelShape SHAPE = Block.box(-13.0, -15.0, -13.0, 29.0, 16.0, 29.0);

    public IceChandelierBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
