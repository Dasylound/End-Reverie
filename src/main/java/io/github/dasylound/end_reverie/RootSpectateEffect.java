package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 根源：喝下根源药水后获得的 60 秒状态效果。
 * 实际旁观者切换、原游戏模式与坐标恢复由 RootSpectateEvents 负责。
 */
public class RootSpectateEffect extends MobEffect {
    public RootSpectateEffect() {
        super(MobEffectCategory.NEUTRAL, 0x9B59B6);
    }
}
