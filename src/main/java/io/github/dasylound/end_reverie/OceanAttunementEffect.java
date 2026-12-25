package io.github.dasylound.end_reverie;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 海洋庇佑：喝下海洋药水后获得的永久标记效果。
 * 实际的水肺与海洋生物和平由 OceanAttunementPermanent / OceanPactEvents 提供，
 * 并把状态写入玩家持久化 NBT，死亡、重进世界、/effect clear 后仍会自动恢复。
 */
public class OceanAttunementEffect extends MobEffect {
    public OceanAttunementEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x1B8FD6);
    }
}
