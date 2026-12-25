package io.github.dasylound.end_reverie;

import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 末影守门人的渲染状态：攻击进度沿用原版，另带踩地动画剩余 tick。 */
@OnlyIn(Dist.CLIENT)
public class GuardianRenderState extends ArmedEntityRenderState {
    /** > 0 时播放「迈左腿 → 猛踩」动画，由服务端同步的 tick 计数递减 */
    public float slamTicks;
}
