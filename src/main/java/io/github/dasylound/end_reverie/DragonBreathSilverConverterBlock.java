package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import io.github.dasylound.end_reverie.item.SilverBatteryItem;
import org.jspecify.annotations.Nullable;

/**
 * 龙息银质信号源转换器：把龙息转化为「银质能量」，供贴着的银发电机当燃料使用。
 *
 * 两种龙息来源：
 * 1) 机器所在位置被喷出的龙息云（末影龙 / 龙息弹等 AreaEffectCloud，粒子为 DRAGON_BREATH）覆盖时，
 *    每次龙息（每朵新覆盖的龙息云）一次性注入 2400 点银质能量，等同 1 瓶龙息；
 * 2) 右键打开 GUI，把龙息瓶放进左侧的能源槽位，自动整瓶转化为银质能量（1 瓶 = 2400 tick 信号）。
 *
 * 朝向约定与银发电机一致：FACING = 玩家放置时所朝方向（正面），银发电机橙红面应贴着本方块放置。
 */
public class DragonBreathSilverConverterBlock extends BaseEntityBlock {
    public static final MapCodec<DragonBreathSilverConverterBlock> CODEC =
        simpleCodec(DragonBreathSilverConverterBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public DragonBreathSilverConverterBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DragonBreathSilverConverterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == EndReverie.DRAGON_BREATH_SILVER_CONVERTER_BE.get()
            ? (lvl, p, st, be) -> DragonBreathSilverConverterBlockEntity.tick(
                    (net.minecraft.server.level.ServerLevel) lvl, p, st, (DragonBreathSilverConverterBlockEntity) be)
            : null;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        // 手持银质电池直接充电：非潜行且电量未满时右键 = 充电动作
        // （Shift+右键照常打开界面；没充到能量时服务端退回打开界面）
        if (SilverBatteryItem.wantsCharge(player, stack)
            && level.getBlockEntity(pos) instanceof DragonBreathSilverConverterBlockEntity converter) {
            if (!level.isClientSide()) {
                if (SilverBatteryItem.chargeFromConverter(stack, converter) > 0) {
                    SilverBatteryItem.playChargeSound(level, pos);
                    return InteractionResult.SUCCESS;
                }
                // 转换器没能量可充：退回打开界面
            } else {
                // 客户端预测：消费右键不打开界面；若服务端改开界面会另行发包
                return InteractionResult.SUCCESS;
            }
        }
        if (!level.isClientSide()) {
            if (level.getBlockEntity(pos) instanceof DragonBreathSilverConverterBlockEntity converter) {
                player.openMenu(converter);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide()) {
            if (!player.isCreative()) {
                // 破坏时同时掉落机器本体与槽位里的龙息瓶
                popResource(level, pos, new ItemStack(EndReverie.DRAGON_BREATH_SILVER_CONVERTER_ITEM.get()));
                if (level.getBlockEntity(pos) instanceof DragonBreathSilverConverterBlockEntity converter) {
                    net.minecraft.world.Containers.dropContents(level, pos, converter);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
