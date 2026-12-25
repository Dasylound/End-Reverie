package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 嗜血：食用血封眼眸后获得的永久增益，死亡时随原版效果清除一并消失。
 * 仅作标记，实际「攻击回血 + 溢出转饱食度」逻辑见 {@link BloodLustEvents}。
 * 与给喋血蝙蝠用的有害效果 bloodthirst（喋血）完全无关。
 */
public class BloodLustEffect extends MobEffect {
    public BloodLustEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xB01E2F);
    }
}
