package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * 放置在方块上的玻璃瓶/药水/药引/瓶装末影精灵。
 * 本体方块极小、无碰撞，实际外观由 {@link PlaceableBottleRenderer} 按方块实体中保存的原物品动态绘制
 * （玻璃瓶身、对应药水颜色的液体、软木塞、标签，以及瓶装末影精灵的发光核心）。
 *
 * <p>右击瓶子直接取回原物品（保留药水效果与自定义颜色），左键/活塞/爆炸破坏也会掉落原物品；
 * 下方支撑方块消失时自动掉落原物品，不会凭空悬空或吞掉物品。
 */
public class PlaceableBottleBlock extends Block implements EntityBlock {

    /** 交互/描边用外形：约 6×13 像素的瓶形，无实体碰撞可自由穿过。 */
    private static final VoxelShape SHAPE = Shapes.box(0.31, 0.0, 0.31, 0.69, 0.78, 0.69);

    public PlaceableBottleBlock(BlockBehaviour.Properties properties) {
        super(properties
            .mapColor(MapColor.COLOR_LIGHT_BLUE)
            .strength(0.3F)
            .noCollision()
            .sound(SoundType.GLASS));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 由方块实体渲染器绘制自定义瓶身，隐藏方块网格模型。 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    /** 下方必须是完整碰撞方块，不允许悬空。 */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isCollisionShapeFullBlock(level, below);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess tickAccess,
                                     BlockPos pos, Direction facing, BlockPos neighborPos,
                                     BlockState neighborState, RandomSource random) {
        if (!canSurvive(state, level, pos)) {
            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof PlaceableBottleBlockEntity be
                && !be.content.isEmpty()) {
                popResource(serverLevel, pos, be.content.copy());
            }
            return Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlaceableBottleBlockEntity(pos, state);
    }

    /** 手持任意物品右击瓶子：直接把瓶子收回到手里/背包。 */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return takeBottle(level, pos, player, hand);
    }

    /** 空手右击瓶子：同样取回原物品。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        return takeBottle(level, pos, player, InteractionHand.MAIN_HAND);
    }

    private static InteractionResult takeBottle(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (!(level.getBlockEntity(pos) instanceof PlaceableBottleBlockEntity be)) {
            return InteractionResult.PASS;
        }
        ItemStack content = be.content.copy();
        if (content.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player.getItemInHand(hand).isEmpty()) {
            player.setItemInHand(hand, content);
        } else if (!player.getInventory().add(content)) {
            player.drop(content, false);
        }
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8F, 1.0F);
        level.removeBlock(pos, false);
        return InteractionResult.SUCCESS;
    }

    /** 左键/活塞/爆炸破坏时掉落保存的原物品（含药水 NBT、瓶装末影精灵等），而非方块自身。 */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PlaceableBottleBlockEntity be
            && !be.content.isEmpty()) {
            return List.of(be.content.copy());
        }
        return List.of();
    }
}
