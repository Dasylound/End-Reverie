package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * 末狱亘古之炉：由 5 个末影块 + 3 个远古残骸围成的专属炉具。
 * 只认两条龙息烧炼链路（普通燃料一律无效）：
 * 粗地狱铁 + 龙息瓶 → 龙息铁锭；
 * 生龙鳞锭 + 龙息瓶 → 龙鳞锭。
 */
public class AncientNetherFurnaceBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public AncientNetherFurnaceBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
            .setValue(FACING, net.minecraft.core.Direction.NORTH)
            .setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AncientNetherFurnaceBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == EndReverie.ANCIENT_NETHER_FURNACE_BE.get()
            ? (lvl, p, st, be) -> AncientNetherFurnaceBlockEntity.tick(
                    (ServerLevel) lvl, p, st, (AncientNetherFurnaceBlockEntity) be)
            : null;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof AncientNetherFurnaceBlockEntity furnace)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        int mode = AncientNetherFurnaceBlockEntity.modeOf(stack);
        if (mode >= 0) {
            if (furnace.isBurning()) {
                player.displayClientMessage(Component.literal("§5末狱亘古之炉：龙息正在烧炼，稍候再投料"), true);
                return InteractionResult.SUCCESS;
            }
            if (furnace.hasRaw() && furnace.getMode() != mode) {
                player.displayClientMessage(Component.literal("§5末狱亘古之炉：请先清空炉内另一种原料"), true);
                return InteractionResult.SUCCESS;
            }
            if (!furnace.canAcceptRaw()) {
                player.displayClientMessage(Component.literal("§5末狱亘古之炉：原料已满（64）"), true);
                return InteractionResult.SUCCESS;
            }
            int add = Math.min(stack.getCount(), 64 - furnace.getRawCount());
            stack.shrink(add);
            furnace.addRaw(add, mode);
            String name = mode == AncientNetherFurnaceBlockEntity.MODE_NETHER_IRON ? "粗地狱铁" : "生龙鳞锭";
            player.displayClientMessage(
                Component.literal("§5末狱亘古之炉：投入" + name + " ×" + add + "，需龙息瓶点火"), true);
            return InteractionResult.SUCCESS;
        }

        if (stack.is(Items.DRAGON_BREATH)) {
            if (furnace.isBurning()) {
                player.displayClientMessage(Component.literal("§5末狱亘古之炉：龙息正在烧炼"), true);
                return InteractionResult.SUCCESS;
            }
            if (furnace.getRawCount() <= 0) {
                player.displayClientMessage(Component.literal("§5末狱亘古之炉：请先放入粗地狱铁或生龙鳞锭"), true);
                return InteractionResult.SUCCESS;
            }
            if (!furnace.igniteWithDragonBreath(player.getUUID())) return InteractionResult.SUCCESS;
            if (!player.isCreative()) stack.shrink(1);
            level.setBlock(pos, state.setValue(LIT, true), 3);
            ServerLevel server = (ServerLevel) level;
            server.sendParticles(ParticleTypes.PORTAL,
                pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5,
                20, 0.25, 0.35, 0.25, 0.02);
            String product = furnace.getMode() == AncientNetherFurnaceBlockEntity.MODE_NETHER_IRON
                ? "龙息铁锭" : "龙鳞锭";
            player.displayClientMessage(
                Component.literal("§5末狱亘古之炉：龙息引燃，正在烧制" + product), true);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }
}
