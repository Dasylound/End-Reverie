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
 * 石化石像鬼的方块实体：保存石化时石像鬼的朝向 yRot（供渲染与入夜还原用），
 * 并在入夜（`!level.isBrightOutside()`）时把方块还原成 {@link GargoyleEntity}。
 *
 * 若白天被玩家挖掉，本方块实体随之消失，tick 不再运行，因此不会复活（按用户确认规则）。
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

    /** 服务端每 tick：入夜则还原为石像鬼实体 */
    public static void tick(Level level, BlockPos pos, BlockState state, PetrifiedGargoyleBlockEntity be) {
        if (level.isClientSide()) return;
        if (level.isBrightOutside()) return; // 白天保持石雕

        float rot = be.yRot;
        // 先移除方块，再生成实体，避免与方块位置冲突
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        GargoyleEntity gargoyle = EndReverie.GARGOYLE.get().create(level, EntitySpawnReason.CONVERSION);
        if (gargoyle != null) {
            gargoyle.setPos(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
            gargoyle.setYRot(rot);
            gargoyle.setYHeadRot(rot);
            gargoyle.setNoAi(false);
            gargoyle.setNoGravity(false);
            level.addFreshEntity(gargoyle);
        }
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
