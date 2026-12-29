package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** 末影能量波渲染状态：起点到瞄准点的相对向量与动画计时。 */
public class EndermanStaffBeamRenderState extends EntityRenderState {
    public float dx;
    public float dy;
    public float dz;
    public float ageInTicks;
}
