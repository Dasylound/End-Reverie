package io.github.dasylound.end_reverie;

/** 由 {@code EntityRenderStateIdMixin} 实现，给渲染状态附上对应实体 id，供手持图层识别施法者。 */
public interface EntityRenderStateIdAccess {
    int endReverie$getEntityId();
    void endReverie$setEntityId(int entityId);
}
