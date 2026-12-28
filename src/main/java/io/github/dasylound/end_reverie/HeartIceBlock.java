package io.github.dasylound.end_reverie;

import net.minecraft.world.level.block.HalfTransparentBlock;

/**
 * 含冰原之心的冰：自然生成在冰刺、冰山与冰堆内部的特殊冰块。
 *
 * <p>外观沿用冰的半透明特性，贴图中央嵌着一枚冰原之心；物理性质同原版冰（打滑、可被精准采集），
 * 但不会执行原版 {@code IceBlock} 的光照融化与破坏后化水逻辑，挖掉后直接掉落
 * {@code end_reverie:ice_heart}。方块属性带 {@code requiresCorrectToolForDrops()}，
 * 配合 {@code minecraft:needs_diamond_tool} 标签，只有钻石镐及更高级别的镐才能挖出掉落物。
 */
public class HeartIceBlock extends HalfTransparentBlock {

    public HeartIceBlock(Properties properties) {
        super(properties);
    }
}
