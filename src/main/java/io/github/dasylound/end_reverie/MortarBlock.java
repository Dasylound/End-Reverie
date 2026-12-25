package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 研钵：工具定位。主手持可研磨材料右键，消耗 1 个材料，产物以掉落物形式从顶部弹出。
 * 参考原版堆肥桶：研磨时播放粒子与音效，产物以 ItemEntity 形式弹出。
 *
 * 配方（均为工作台/研钵右键，不是数据驱动配方）：
 * - 银丝    -> 3 银粉（堆肥桶粒子）
 * - 末影珍珠 -> 1 末影粉（末影传送门粒子），末影粉再与烈焰粉、萤石粉合成影化粉
 */
public class MortarBlock extends Block {
    public static final MapCodec<MortarBlock> CODEC = simpleCodec(MortarBlock::new);

    private static final int SILVER_YIELD = 3;
    private static final int ENDER_YIELD = 1;

    public MortarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    /** 主手持银丝 / 末影珍珠右键研钵：消耗 1 个，弹出对应粉末。 */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                                          BlockPos pos, Player player, InteractionHand hand,
                                          BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        Item resultItem;
        int yield;
        ParticleOptions particleType;
        if (stack.is(EndReverie.SILVER_WIRE.get())) {
            resultItem = EndReverie.SILVER_POWDER.get();
            yield = SILVER_YIELD;
            particleType = ParticleTypes.COMPOSTER;
        } else if (stack.is(Items.ENDER_PEARL)) {
            resultItem = EndReverie.ENDER_POWDER.get();
            yield = ENDER_YIELD;
            particleType = ParticleTypes.PORTAL;
        } else {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide()) {
            ServerLevel serverLevel = (ServerLevel) level;

            // 消耗 1 个输入（创造模式不消耗，与堆肥桶一致）
            stack.consume(1, player);

            // 产物以掉落物形式从研钵上方弹出（堆肥桶式）
            ItemStack result = new ItemStack(resultItem, yield);
            double dx = pos.getX() + 0.5D;
            double dy = pos.getY() + 0.9D;
            double dz = pos.getZ() + 0.5D;
            ItemEntity entity = new ItemEntity(serverLevel, dx, dy, dz, result);
            entity.setDeltaMovement(serverLevel.random.nextGaussian() * 0.05D, 0.12D,
                serverLevel.random.nextGaussian() * 0.05D);
            serverLevel.addFreshEntity(entity);

            // 粒子与音效：位置取方块上表面之上
            double top = state.getShape(level, pos).max(net.minecraft.core.Direction.Axis.Y, 0.0D, 1.0D) + 0.03125D;
            RandomSource random = level.getRandom();
            for (int i = 0; i < 10; i++) {
                double vx = random.nextGaussian() * 0.02D;
                double vy = random.nextGaussian() * 0.02D;
                double vz = random.nextGaussian() * 0.02D;
                level.addParticle(particleType,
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
