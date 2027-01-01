package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * 银发电机：贴着高炉放置，读取高炉燃料槽里的燃料，按时长输出递减的红石模拟信号。
 * 右键打开 GUI，可放入最多 9 节银质电池（石像鬼之核制银质电池）：
 * 高炉 / 龙息银质信号源转换器都不在场时，发电机自动耗用机内电池供能。
 *
 * 朝向约定：FACING = 橙红三角面朝向（贴高炉的那一面）。
 * 玩家放置时 FACING = 玩家所朝方向，因此玩家面朝高炉放置即可让橙红面贴住高炉。
 * 扁形口在相反面（opposite FACING），比较器放在那一侧读取信号。
 */
public class SilverGeneratorBlock extends BaseEntityBlock {
    public static final MapCodec<SilverGeneratorBlock> CODEC = simpleCodec(SilverGeneratorBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 供能中点亮（发光 + 点亮贴图）：输出信号 > 0 时为 true。 */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public SilverGeneratorBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
            .setValue(FACING, Direction.NORTH)
            .setValue(LIT, Boolean.FALSE));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // 玩家面朝的方向 = 橙红面朝向 = 高炉方向
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SilverGeneratorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // 只在服务端跑倒计时；客户端不需要
        if (level.isClientSide()) return null;
        return createTickerHelper(type, EndReverie.SILVER_GENERATOR_BE_TYPE.get(), SilverGeneratorBlockEntity::tick);
    }

    // 方块有实体，渲染走模型
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    // 右键打开 GUI：放入 / 取出银质电池
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide()) {
            if (level.getBlockEntity(pos) instanceof SilverGeneratorBlockEntity generator) {
                player.openMenu(generator);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide()) {
            if (!player.isCreative()) {
                // 破坏时掉落机器本体与机内所有银质电池
                popResource(level, pos, new ItemStack(EndReverie.SILVER_GENERATOR_ITEM.get()));
                if (level.getBlockEntity(pos) instanceof SilverGeneratorBlockEntity generator) {
                    Containers.dropContents(level, pos, generator);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    // 作为红石信号源：红石线/红石粉可直接从任意面取电（这是玩家最常用的接线方式）
    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SilverGeneratorBlockEntity generator) {
            return generator.getSignalStrength();
        }
        return 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        // 中继器/比较器可直线取电，与 getSignal 保持一致
        return getSignal(state, level, pos, direction);
    }

    // 同时支持比较器读取模拟信号（任意面可读，与原版容器一致）
    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SilverGeneratorBlockEntity generator) {
            return generator.getSignalStrength();
        }
        return 0;
    }
}
