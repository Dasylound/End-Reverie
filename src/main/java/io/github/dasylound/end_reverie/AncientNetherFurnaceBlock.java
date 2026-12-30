package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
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
import org.jspecify.annotations.Nullable;

/**
 * 末狱亘古之炉：5 个末影块 + 3 个远古残骸围成的专属炉具。
 * 方块本身套原版 AbstractFurnaceBlock（自带朝向、LIT、红石比较器与坍塌掉落），
 * 右键打开与原版熔炉一致的 GUI；燃料只允许龙息瓶。
 */
public class AncientNetherFurnaceBlock extends AbstractFurnaceBlock {

    public static final MapCodec<AncientNetherFurnaceBlock> CODEC =
        net.minecraft.world.level.block.state.BlockBehaviour.simpleCodec(AncientNetherFurnaceBlock::new);

    public AncientNetherFurnaceBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends AbstractFurnaceBlock> codec() {
        return CODEC;
    }

    @Override
    protected void openContainer(Level level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof AncientNetherFurnaceBlockEntity furnace) {
            player.openMenu(furnace);
        }
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AncientNetherFurnaceBlockEntity(pos, state);
    }

    /** 服务端 ticker：走本炉专用 tick（龙息燃料 + 亘古之炉专属/原版熔炼配方）。 */
    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == EndReverie.ANCIENT_NETHER_FURNACE_BE.get()
            ? (lvl, p, st, be) -> AncientNetherFurnaceBlockEntity.tick(
                    (ServerLevel) lvl, p, st, (AncientNetherFurnaceBlockEntity) be)
            : null;
    }
}
