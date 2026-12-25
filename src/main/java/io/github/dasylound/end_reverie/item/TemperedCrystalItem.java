package io.github.dasylound.end_reverie.item;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.common.util.Result;

/**
 * 淬炼水枪晶段：普通攻击使用原版爆炸伤害类型（minecraft:explosion），
 * 暴击命中时在目标附近触发一次末影水晶爆炸（半径 6.0，无友伤、不破坏方块）。
 */
public class TemperedCrystalItem extends Item {
    private static final ResourceKey<DamageType> EXPLOSION = DamageTypes.EXPLOSION;

    public TemperedCrystalItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public DamageSource getItemDamageSource(LivingEntity attacker) {
        return new DamageSource(
            attacker.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(EXPLOSION),
            attacker
        );
    }

    /** 暴击命中时，在被命中的敌人附近触发末影水晶级爆炸：无友伤、不破坏方块。 */
    public static void onCriticalHit(CriticalHitEvent event) {
        if (event.getResult() == Result.DENY) return;
        if (!event.isVanillaCritical() && event.getResult() != Result.ALLOW) return;

        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof TemperedCrystalItem)) return;
        if (!(event.getTarget() instanceof LivingEntity target)) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        DamageSource source = new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(EXPLOSION),
            player
        );
        ExplosionDamageCalculator calculator = new ExplosionDamageCalculator() {
            @Override
            public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
                if (player.isAlliedTo(entity)) return false;
                if (entity instanceof OwnableEntity ownable && ownable.getOwner() == player) return false;
                return super.shouldDamageEntity(explosion, entity);
            }
        };
        level.explode(player, source, calculator,
            target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
            6.0F, false, Level.ExplosionInteraction.NONE);
    }
}
