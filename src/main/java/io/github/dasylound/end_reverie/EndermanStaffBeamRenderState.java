package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** 末影能量波渲染状态：杖首到准星命中点的相对向量、起点修正与动画计时。 */
public class EndermanStaffBeamRenderState extends EntityRenderState {
    public float dx;
    public float dy;
    public float dz;
    /** 本地算出的杖首与实体插值位置之间的偏差，用于让光束零延迟地贴在武器上。 */
    public float ox;
    public float oy;
    public float oz;
    public float ageInTicks;
}
