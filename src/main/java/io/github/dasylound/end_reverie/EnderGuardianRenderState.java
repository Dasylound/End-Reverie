package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 末影守卫渲染状态：在标准生物状态上补一个攻击动画进度。 */
@OnlyIn(Dist.CLIENT)
public class EnderGuardianRenderState extends LivingEntityRenderState {
    public float attackTime;
    public boolean shielded;
}
