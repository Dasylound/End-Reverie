package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 石化石像鬼的方块实体：仅用于兼容早期存档中残留的隐形方块。
 * 入夜（`!level.isBrightOutside()`）时自动移除本方块，让同位常驻的 {@link GargoyleEntity}
 * 恢复幻翼飞行与攻击；新生成的石像鬼白天不再放置本方块，脚底直接贴地。
 */
public class PetrifiedGargoyleBlockEntity extends BlockEntity {
    private static final String NBT_Y_ROT = "yRot";

    private float yRot = 0.0F;

    public PetrifiedGargoyleBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.PETRIFIED_GARGOYLE_BE.get(), pos, state);
    }

    public float getYRot() {
        return this.yRot;
    }

    public void setYRot(float yRot) {
        this.yRot = yRot;
        this.setChanged();
    }

    /** 服务端每 tick：入夜则移除隐形方块，同位常驻的石像鬼实体会自动恢复飞行与攻击 */
    public static void tick(Level level, BlockPos pos, BlockState state, PetrifiedGargoyleBlockEntity be) {
        if (level.isClientSide()) return;
        if (level.isBrightOutside()) return; // 白天保持可挖石雕
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putFloat(NBT_Y_ROT, this.yRot);
        return tag;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putFloat(NBT_Y_ROT, this.yRot);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.yRot = input.getFloatOr(NBT_Y_ROT, 0.0F);
    }
}
