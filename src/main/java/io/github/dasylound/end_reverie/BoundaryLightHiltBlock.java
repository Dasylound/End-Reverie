package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 倒立插在地上的界限之光·执剑之柄，高 3/4 格，横截面按贴图宽高比等比缩放。
 * 只能放在完整方块上方，不可悬空；用红石粉或银粉右键有 30% 成功并化为武器「界限之光」。
 * 无论成败都消耗 1 个粉末；失败保留剑柄、红色粒子，成功消失、金色粒子并点燃下方方块。
 */
public class BoundaryLightHiltBlock extends Block implements EntityBlock {
    // 最旧版半格高模型：4~12 格宽、0~8 格高
    private static final VoxelShape SHAPE = Shapes.box(0.25, 0.0, 0.25, 0.75, 0.5, 0.75);
    private static final DustParticleOptions FAIL_PARTICLE = new DustParticleOptions(0xE53935, 1.0F);
    private static final DustParticleOptions SUCCESS_PARTICLE = new DustParticleOptions(0xFFD54F, 1.0F);

    public BoundaryLightHiltBlock(BlockBehaviour.Properties properties) {
        super(properties
            .mapColor(MapColor.COLOR_BLUE)
            .strength(0.6F)
            .sound(SoundType.STONE));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 下方必须是完整碰撞方块，不允许悬空或放在半砖/楼梯等不完整方块上。 */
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
            return Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    /** 由方块实体渲染器按随机偏移/微倾角绘制，隐藏网格对齐的原版渲染。 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BoundaryLightHiltBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.REDSTONE) && !stack.is(EndReverie.SILVER_POWDER.get())) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel) {
            if (!player.isCreative()) stack.consume(1, player);
            double cx = pos.getX() + 0.5;
            double cy = pos.getY() + 0.45;
            double cz = pos.getZ() + 0.5;
            if (level.random.nextFloat() < 0.30F) {
                level.removeBlock(pos, false);
                popResource(level, pos, new ItemStack(EndReverie.BOUNDARY_LIGHT.get()));
                serverLevel.sendParticles(SUCCESS_PARTICLE, cx, cy, cz, 24, 0.32, 0.45, 0.32, 0.06);
                tryIgnite(level, pos);
                for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
                    if (level.random.nextFloat() < 0.25F) {
                        tryIgnite(level, pos.relative(dir));
                    }
                }
                level.playSound(null, pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 1.0F, 1.0F);
            } else {
                serverLevel.sendParticles(FAIL_PARTICLE, cx, cy, cz, 12, 0.25, 0.3, 0.25, 0.04);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** 仅在满足火焰存活条件且位置可替换时点燃。 */
    private static void tryIgnite(Level level, BlockPos pos) {
        BlockState fire = Blocks.FIRE.defaultBlockState();
        if (level.getBlockState(pos).canBeReplaced() && fire.canSurvive(level, pos)) {
            level.setBlock(pos, fire, 3);
        }
    }
}
