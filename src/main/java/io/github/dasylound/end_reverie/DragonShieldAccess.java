package io.github.dasylound.end_reverie;

/**
 * 末影龙锁血护盾状态（服务端规则 → 客户端渲染同步用）。
 * 由 {@code mixin/EnderDragonShieldSyncMixin} 以 SynchedEntityData 实现。
 */
public interface DragonShieldAccess {

    void endReverie$setShielded(boolean shielded);

    boolean endReverie$isShielded();
}
