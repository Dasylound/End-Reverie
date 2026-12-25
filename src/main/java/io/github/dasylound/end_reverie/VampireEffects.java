package io.github.dasylound.end_reverie;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 下级吸血鬼相关的状态效果注册。
 */
public final class VampireEffects {
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
        DeferredRegister.create(Registries.MOB_EFFECT, EndReverie.MODID);

    /**
     * 抑制吸血：银剑命中下级吸血鬼后施加。
     * 效果存在期间，下级吸血鬼的吸血（攻击回血）停止。
     * 有害效果，紫红色粒子（颜色 0xFF5555）。
     */
    public static final RegistryObject<MobEffect> SUPPRESS_LIFESTEAL =
        MOB_EFFECTS.register("suppress_lifesteal", SuppressLifestealEffect::new);

    /**
     * 喋血：高级吸血鬼召唤的蝙蝠被给予无限时长，使其变为敌对并拥有吸血能力。
     * 有害效果，血红粒子（0xAA1122）。
     */
    public static final RegistryObject<MobEffect> BLOODTHIRST =
        MOB_EFFECTS.register("bloodthirst", BloodthirstEffect::new);

    /** 墨缚：墨均命中施加，移动/攻击/挖掘统一降 50%，持续 5 秒。 */
    public static final RegistryObject<MobEffect> INK_SLOW =
        MOB_EFFECTS.register("ink_slow", InkSlowEffect::new);

    /** 嗜血：食用血封眼眸后永久获得，攻击命中回 5% 最大生命，溢出补饱食度/饱和度；死亡时清除。 */
    public static final RegistryObject<MobEffect> BLOOD_LUST =
        MOB_EFFECTS.register("blood_lust", BloodLustEffect::new);

    private VampireEffects() {}
}
