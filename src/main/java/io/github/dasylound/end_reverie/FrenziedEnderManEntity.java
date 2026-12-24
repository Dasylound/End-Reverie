package io.github.dasylound.end_reverie;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.Level;

/**
 * 狂暴末影人：外观完全沿用原版末影人骨架与身体贴图，
 * 仅把眼睛换成红色、并让嘴永远不闭合（由 {@link FrenziedEnderManRenderer}
 * 强制渲染状态 isCreepy = true 实现，不改动实体逻辑与音效）。
 *
 * 本阶段只做模型层；属性、攻击行为、末地对半生成等后续内容另行实现。
 */
public class FrenziedEnderManEntity extends EnderMan {

    public FrenziedEnderManEntity(EntityType<? extends EnderMan> type, Level level) {
        super(type, level);
    }
}
