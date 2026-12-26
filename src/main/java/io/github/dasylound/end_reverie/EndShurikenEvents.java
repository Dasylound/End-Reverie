package io.github.dasylound.end_reverie;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;

/**
 * 末影手里剑配套事件：
 * - 「重力」效果每 tick 施加额外向下加速度（1 秒 1 级），把被抬升 10 格的目标狠狠拽回地面
 * - 客户端手持/蓄力时紫色末影粒子朝手中汇聚
 */
public final class EndShurikenEvents {

    private static final double GRAVITY_PULL = 0.09D;

    private EndShurikenEvents() {}

    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (!living.isAlive()) return;
        MobEffectInstance effect = living.getEffect(EndReverie.GRAVITY.getHolder().orElseThrow());
        if (effect == null) return;

        Vec3 motion = living.getDeltaMovement();
        double extra = GRAVITY_PULL * (effect.getAmplifier() + 1);
        living.setDeltaMovement(motion.x, motion.y - extra, motion.z);
        living.hurtMarked = true;
        if (living.level().isClientSide()) {
            living.level().addParticle(ParticleTypes.PORTAL,
                living.getX() + (living.level().getRandom().nextDouble() - 0.5D) * 0.8D,
                living.getY() + living.level().getRandom().nextDouble() * 1.4D,
                living.getZ() + (living.level().getRandom().nextDouble() - 0.5D) * 0.8D,
                0.0D, -0.25D, 0.0D);
        }
    }

    /** 客户端：手持手里剑时紫色粒子环绕，蓄力时向掌心汇聚。 */
    public static void onClientPostTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) return;
        if (!player.getMainHandItem().is(EndReverie.END_SHURIKEN.get())
            && !player.getOffhandItem().is(EndReverie.END_SHURIKEN.get())) return;

        boolean charging = player.isUsingItem()
            && player.getUseItem().is(EndReverie.END_SHURIKEN.get());
        Vec3 look = player.getViewVector(1.0F);
        Vec3 right = look.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        Vec3 up = right.cross(look).normalize();
        Vec3 anchor = player.getEyePosition().add(look.scale(0.45D)).add(up.scale(-0.28D));
        int count = charging ? 5 : 2;
        for (int i = 0; i < count; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = charging ? 0.35D + level.getRandom().nextDouble() * 0.30D
                : 0.16D + level.getRandom().nextDouble() * 0.18D;
            Vec3 pos = anchor.add(right.scale(Math.cos(angle) * radius))
                .add(up.scale(Math.sin(angle) * radius));
            Vec3 inward = charging
                ? anchor.subtract(pos).normalize().scale(0.35D)
                : new Vec3(0.0D, 0.05D, 0.0D);
            level.addParticle(ParticleTypes.PORTAL, pos.x, pos.y, pos.z,
                inward.x, inward.y, inward.z);
        }
    }
}
