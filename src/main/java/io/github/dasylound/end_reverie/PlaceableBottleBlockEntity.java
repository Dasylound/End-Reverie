package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 保存被放置在方块上的原物品（玻璃瓶/药水/药引/瓶装末影精灵）与摆放朝向。
 * 同时保存一份「视觉摘要」（液体颜色、是否有液体/标签/精灵），随方块实体更新标签同步到客户端，
 * 即使某次 ItemStack 网络解码失败也不会变成看不出内容的空瓶。
 */
public class PlaceableBottleBlockEntity extends BlockEntity {

    public ItemStack content = ItemStack.EMPTY;
    public float yaw = 0.0F;

    /** 客户端渲染用的视觉摘要；由放置端写入并随更新标签同步。 */
    public boolean visualSynced = false;
    public int visualRgb = 0;
    public int visualAccentRgb = 0xFFFFFF;
    public int visualStyle = PlaceableBottleColors.STYLE_STANDARD;
    public boolean visualHasLiquid = false;
    public boolean visualHasLabel = false;
    public boolean visualHasSprite = false;

    public PlaceableBottleBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.PLACED_BOTTLE_BE.get(), pos, state);
    }

    /** 从当前保存的原物品刷新视觉摘要，放置与读取后都必须调用。 */
    public void syncFromContent() {
        PlaceableBottleColors.Look look = PlaceableBottleColors.look(content);
        visualRgb = look.rgb();
        visualAccentRgb = look.accentRgb();
        visualStyle = look.style();
        visualHasLiquid = look.hasLiquid();
        visualHasLabel = look.hasLabel();
        visualHasSprite = look.hasSprite();
        visualSynced = true;
    }

    /** 渲染器统一入口：优先用同步过来的视觉摘要，旧数据才回退解析 ItemStack。 */
    public PlaceableBottleColors.Look visualLook() {
        if (visualSynced) {
            return new PlaceableBottleColors.Look(visualRgb, visualAccentRgb, visualStyle,
                visualHasLiquid, visualHasLabel, visualHasSprite);
        }
        return PlaceableBottleColors.look(content);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!content.isEmpty()) {
            output.store("content", ItemStack.CODEC, content);
        }
        output.putFloat("yaw", yaw);
        writeVisual(output);
    }

    /**
     * 1.21.11 的 BlockEntity.getUpdateTag 默认返回空标签，必须显式写入。
     * 注意：CompoundTag.store(String, Codec, T) 使用无 RegistryAccess 的 NbtOps，
     * ItemStack.CODEC 在编码含药水/附魔等注册表引用的组件时会失败（静默丢弃 content 键），
     * 所以这里必须用带 registries 的 TagValueOutput 构造更新标签。
     */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        if (!content.isEmpty()) {
            output.store("content", ItemStack.CODEC, content);
        }
        output.putFloat("yaw", yaw);
        writeVisual(output);
        return output.buildResult();
    }

    private void writeVisual(ValueOutput output) {
        output.putBoolean("visualSynced", visualSynced);
        output.putInt("visualRgb", visualRgb);
        output.putInt("visualAccentRgb", visualAccentRgb);
        output.putInt("visualStyle", visualStyle);
        output.putBoolean("visualHasLiquid", visualHasLiquid);
        output.putBoolean("visualHasLabel", visualHasLabel);
        output.putBoolean("visualHasSprite", visualHasSprite);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        content = input.read("content", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        yaw = input.getFloatOr("yaw", 0.0F);
        visualSynced = input.getBooleanOr("visualSynced", false);
        visualRgb = input.getIntOr("visualRgb", 0);
        visualAccentRgb = input.getIntOr("visualAccentRgb", 0xFFFFFF);
        visualStyle = input.getIntOr("visualStyle", PlaceableBottleColors.STYLE_STANDARD);
        visualHasLiquid = input.getBooleanOr("visualHasLiquid", false);
        visualHasLabel = input.getBooleanOr("visualHasLabel", false);
        visualHasSprite = input.getBooleanOr("visualHasSprite", false);
    }
}
