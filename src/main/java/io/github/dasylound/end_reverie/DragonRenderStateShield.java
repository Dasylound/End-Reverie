package io.github.dasylound.end_reverie;

/**
 * 末影龙渲染状态上的护盾标记（客户端渲染用）。
 * 由 {@code mixin/EnderDragonRenderStateMixin} 实现。
 */
public interface DragonRenderStateShield {

    void endReverie$setShielded(boolean shielded);

    boolean endReverie$isShielded();
}
