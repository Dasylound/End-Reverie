package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 界限之光：短刃剑，右键按住蓄力（参考弓箭），松手消耗 3 耐久发射横扫形状的范围火焰（不穿透，类似烈焰人子弹）。
 * 火球固定 5 点伤害（与原版烈焰人小火球一致）。
 */
public class BoundaryLightItem extends Item {
    /** 蓄满所需 tick（20 tick = 1 秒）。 */
    private static final int FULL_CHARGE_TICKS = 20;
    /** 每多蓄力 5 tick 多发 1 颗，初始 1 颗、蓄满 5 颗。 */
    private static final int TICKS_PER_EXTRA_FIREBALL = 5;
    private static final int MAX_FIREBALLS = 5;
    /** 横向间距与相邻火球散射夹角（度）。 */
    private static final double SPREAD = 0.35;
    private static final float SCATTER_DEG = 6.0F;
    /** 单颗火球伤害（与原版烈焰人子弹一致，不随蓄力变化）。 */
    private static final float BASE_FIREBALL_DAMAGE = 5.0F;
    private static final int DURABILITY_COST = 3;

    public BoundaryLightItem(Properties properties) {
        super(properties);
    }

    /** 与弓一致：按住右键可持续蓄力，松手由 releaseUsing 发射。 */
    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    /** 与弓一致的拉弓蓄力动作。 */
    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.SUCCESS;
    }

    /** 松手按蓄力时长发射横扫火焰，每颗固定 5 点伤害。 */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remainingUseTicks) {
        if (!level.isClientSide() && entity instanceof Player player) {
            int chargedTicks = getUseDuration(stack, entity) - remainingUseTicks;
            fire(player, stack, chargedTicks);
        }
        return super.releaseUsing(stack, level, entity, remainingUseTicks);
    }

    /** 松手发射横扫火焰：初始 1 颗，每蓄力 5 tick 多 1 颗，最多 5 颗，带扇形散射，命中即消失。 */
    private static void fire(Player player, ItemStack stack, int chargedTicks) {
        if (!(stack.getItem() instanceof BoundaryLightItem)) return;
        if (stack.getDamageValue() + DURABILITY_COST > stack.getMaxDamage()) return;

        int count = Math.min(MAX_FIREBALLS, 1 + Math.max(0, chargedTicks) / TICKS_PER_EXTRA_FIREBALL);
        Level level = player.level();
        Vec3 dir = player.getViewVector(1.0F).normalize();
        Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
        if (right.lengthSqr() > 1.0E-6) right = right.normalize();
        else right = Vec3.ZERO;

        Vec3 origin = player.getEyePosition().add(dir.scale(0.6)).add(0, -0.15, 0);
        float damage = BASE_FIREBALL_DAMAGE;
        for (int i = 0; i < count; i++) {
            double offset = (i - (count - 1) / 2.0) * SPREAD;
            Vec3 start = origin.add(right.scale(offset));
            float angle = (i - (count - 1) / 2.0F) * SCATTER_DEG;
            Vec3 shotDir = dir.yRot(angle);
            BoundaryFireball ball = new BoundaryFireball(level, player, shotDir.scale(1.2), damage);
            ball.setPos(start);
            level.addFreshEntity(ball);
        }
        if (!player.isCreative()) {
            stack.hurtAndBreak(DURABILITY_COST, player, InteractionHand.MAIN_HAND);
        }
    }

    /** 可自定义伤害的烈焰人子弹（命中即销毁，不穿透）。 */
    public static class BoundaryFireball extends SmallFireball {
        private final float damage;

        public BoundaryFireball(Level level, LivingEntity owner, Vec3 direction, float damage) {
            super(level, owner, direction);
            this.damage = damage;
        }

        @Override
        protected void onHitEntity(EntityHitResult result) {
            Entity target = result.getEntity();
            Entity owner = getOwner();
            int fireTicks = target.getRemainingFireTicks();
            target.setRemainingFireTicks(100);
            DamageSource source = damageSources().fireball(this, owner);
            if (!target.hurtServer((ServerLevel) level(), source, damage)) {
                target.setRemainingFireTicks(fireTicks);
            }
            discard();
        }
    }
}
