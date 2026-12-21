package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 研钵：工具定位。主手持银丝右键，消耗 1 个银丝，掉出 3 份银粉（掉落物形式）。
 * 参考原版堆肥桶：研磨时播放 Composter 粒子与音效，产物以 ItemEntity 形式从方块顶部弹出。
 * 注：临时银特质附魔（16 银粉 / 30 秒）后续接入，当前仅实现研磨产出。
 */
public class MortarBlock extends Block {
    public static final MapCodec<MortarBlock> CODEC = simpleCodec(MortarBlock::new);

    /** 每次研磨的银粉产出数量 */
    private static final int YIELD = 3;

    public MortarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    /** 主手持银丝右键研钵：消耗 1 银丝，掉出 3 银粉。 */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                                          BlockPos pos, Player player, InteractionHand hand,
                                          BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !stack.is(EndReverie.SILVER_WIRE.get())) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide()) {
            ServerLevel serverLevel = (ServerLevel) level;

            // 消耗 1 个银丝（创造模式不消耗，与堆肥桶一致）
            stack.consume(1, player);

            // 产物以掉落物形式从研钵上方弹出（堆肥桶式）
            ItemStack result = new ItemStack(EndReverie.SILVER_POWDER.get(), YIELD);
            double dx = pos.getX() + 0.5D;
            double dy = pos.getY() + 0.9D;
            double dz = pos.getZ() + 0.5D;
            ItemEntity entity = new ItemEntity(serverLevel, dx, dy, dz, result);
            entity.setDeltaMovement(serverLevel.random.nextGaussian() * 0.05D, 0.12D,
                serverLevel.random.nextGaussian() * 0.05D);
            serverLevel.addFreshEntity(entity);

            // 堆肥桶式粒子与音效：位置取方块上表面之上
            double top = state.getShape(level, pos).max(net.minecraft.core.Direction.Axis.Y, 0.0D, 1.0D) + 0.03125D;
            RandomSource random = level.getRandom();
            for (int i = 0; i < 10; i++) {
                double vx = random.nextGaussian() * 0.02D;
                double vy = random.nextGaussian() * 0.02D;
                double vz = random.nextGaussian() * 0.02D;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.COMPOSTER,
                    pos.getX() + 0.1875D + random.nextFloat() * 0.625D,
                    pos.getY() + top,
                    pos.getZ() + 0.1875D + random.nextFloat() * 0.625D,
                    vx, vy, vz);
            }
            level.playLocalSound(pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1.0F, 1.0F, false);
        }

        return InteractionResult.SUCCESS;
    }
}
