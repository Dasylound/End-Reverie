package io.github.dasylound.end_reverie.item;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;

/**
 * 鞣弱水御晶胞：近战攻击使用自定义的爆炸类伤害类型 end_reverie:frail_grasp，
 * 这样死亡消息走我们自己的 death.attack.frail_grasp 系列，不会出现未翻译的英文键名。
 */
public class FrailCrystalGraspItem extends Item {
    private static final ResourceKey<DamageType> DAMAGE_TYPE =
        ResourceKey.create(Registries.DAMAGE_TYPE,
            io.github.dasylound.end_reverie.EndReverie.id("frail_grasp"));

    public FrailCrystalGraspItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public DamageSource getItemDamageSource(LivingEntity attacker) {
        return new DamageSource(
            attacker.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE_TYPE),
            attacker
        );
    }
}
