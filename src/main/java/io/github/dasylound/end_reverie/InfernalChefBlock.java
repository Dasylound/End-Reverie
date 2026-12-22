package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * 炼狱厨子方块：套原版熔炉（AbstractFurnaceBlock，自带 LIT 状态、朝面、比较器信号、坍塌掉落）。
 * 右键打开原版熔炉 GUI；每 tick 由自定义 ticker 驱动“火不灭”逻辑。
 * 贴图暂用原版熔炉，等用户提供 blast_hellfurnace 的 PNG 后替换。
 */
public class InfernalChefBlock extends AbstractFurnaceBlock {

    public InfernalChefBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void openContainer(Level level, BlockPos pos, Player player) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof InfernalChefBlockEntity chef) {
            player.openMenu(chef);
        }
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InfernalChefBlockEntity(pos, state);
    }

    /** 服务端 ticker：走自定义 tick（锁燃烧时间），不用原版 createFurnaceTicker。 */
    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == EndReverie.INFERNAL_CHEF_BE.get()
            ? (lvl, p, st, be) -> InfernalChefBlockEntity.tick(
                    (ServerLevel) lvl, p, st, (InfernalChefBlockEntity) be)
            : null;
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends AbstractFurnaceBlock> codec() {
        return CODEC;
    }

    public static final com.mojang.serialization.MapCodec<InfernalChefBlock> CODEC =
        net.minecraft.world.level.block.state.BlockBehaviour.simpleCodec(InfernalChefBlock::new);
}
