package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 插在冰原最高方块上的雪国胜利之剑：本体无碰撞、不可破坏，外观由
 * {@link SnowlandVictoryShrineRenderer} 绘制成剑尖没入下方方块的长剑。
 * 右键（空手或手持物品均可）尝试拔剑，条件校验见 {@link SnowlandVictoryShrine#tryPickup}。
 */
public class SnowlandVictoryShrineBlock extends Block implements EntityBlock {

    /** 供射线选取与描边使用的小截面轮廓（无碰撞，可自由穿过）。 */
    private static final VoxelShape SHAPE = Shapes.box(0.34D, 0.0D, 0.34D, 0.66D, 1.0D, 0.66D);
    private static final DustParticleOptions AURA_DUST = new DustParticleOptions(0x9FE0FF, 0.9F);

    public SnowlandVictoryShrineBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 本体隐藏，由方块实体渲染器绘制插在地块上的长剑。 */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SnowlandVictoryShrineBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return tryPickup(level, pos, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        return tryPickup(level, pos, player);
    }

    private static InteractionResult tryPickup(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel
            && player instanceof ServerPlayer serverPlayer) {
            SnowlandVictoryShrine.tryPickup(serverLevel, pos, serverPlayer);
        }
        return InteractionResult.SUCCESS;
    }

    /** 剑身周围偶尔飘起雪花与淡冰蓝光尘，方便远处注意到插在最高点的剑。 */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(4) == 0) {
            double x = pos.getX() + 0.5D + (random.nextDouble() - 0.5D) * 0.5D;
            double y = pos.getY() + 0.7D + random.nextDouble() * 0.6D;
            double z = pos.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 0.5D;
            level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z,
                (random.nextDouble() - 0.5D) * 0.02D, -0.02D, (random.nextDouble() - 0.5D) * 0.02D);
        }
        if (random.nextInt(7) == 0) {
            double x = pos.getX() + 0.5D + (random.nextDouble() - 0.5D) * 0.45D;
            double y = pos.getY() + 0.15D + random.nextDouble();
            double z = pos.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 0.45D;
            level.addParticle(AURA_DUST, x, y, z, 0.0D, 0.02D, 0.0D);
        }
        // 淡淡上升的冰蓝光尘光柱：/locate 只指向候选区块中心，方便在 24 格范围内远远看到插剑处
        if (random.nextInt(2) == 0) {
            double a = random.nextDouble() * Math.PI * 2.0D;
            double r = random.nextDouble() * 0.10D;
            double x = pos.getX() + 0.5D + Math.cos(a) * r;
            double y = pos.getY() + 1.2D + random.nextDouble() * 9.0D;
            double z = pos.getZ() + 0.5D + Math.sin(a) * r;
            level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.SNOWFLAKE : AURA_DUST,
                x, y, z, 0.0D, 0.04D, 0.0D);
        }
    }
}
