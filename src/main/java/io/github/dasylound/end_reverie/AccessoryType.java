package io.github.dasylound.end_reverie;

/**
 * 饰品类别：决定饰品佩戴在人物身上的位置与渲染方式。
 * 目前只有项链一类；后续新增戒指、腰带等饰品时在这里加类别，
 * 并在渲染层按类别分别渲染到对应身体部位。
 */
public enum AccessoryType {
    /** 项链：环绕颈部的链条 + 垂在胸前的吊坠。 */
    NECKLACE
}
