package io.github.dasylound.end_reverie;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 黑木树叶：灰紫色；系列硬度 3，铲适宜。
 * 铲子破坏时只概率掉落木棍或黑木精丸；剪刀/精准采集可完整剪下树叶方块；其他工具无掉落。
 */
public class BlackwoodLeavesBlock extends LeavesBlock {
    public static final MapCodec<BlackwoodLeavesBlock> CODEC = simpleCodec(BlackwoodLeavesBlock::new);

    public BlackwoodLeavesBlock(Properties properties) {
        super(0.05F, properties);
    }

    @Override public MapCodec<? extends LeavesBlock> codec() { return CODEC; }

    @Override
    protected void spawnFallingLeavesParticle(Level level, BlockPos pos, RandomSource random) {
        // 黑木树叶不额外生成飘落叶粒子
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                              BlockEntity blockEntity, ItemStack tool) {
        if (!level.isClientSide() && !player.isCreative()) {
            if (tool.is(Items.SHEARS) || hasSilkTouch(tool)) {
                Block.popResource(level, pos, new ItemStack(this));
            } else if (tool.is(ItemTags.SHOVELS)) {
                RandomSource random = level.random;
                if (random.nextFloat() < 0.12F) {
                    Block.popResource(level, pos, new ItemStack(EndReverie.BLACKWOOD_PILL.get()));
                } else if (random.nextFloat() < 0.35F) {
                    Block.popResource(level, pos, new ItemStack(Items.STICK, 1 + random.nextInt(2)));
                }
            }
        }
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
    }

    private static boolean hasSilkTouch(ItemStack stack) {
        var ench = stack.get(DataComponents.ENCHANTMENTS);
        if (ench == null) return false;
        for (var entry : ench.entrySet()) {
            if (entry.getKey().unwrapKey().filter(k -> k.equals(Enchantments.SILK_TOUCH)).isPresent()) {
                return true;
            }
        }
        return false;
    }
}
