package io.github.dasylound.end_reverie;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 墨均服务端战斗：长按持续攻击时对前方 15 格、朝向锥内的生物结算伤害，
 * 每 0.3 秒一次，消耗耐久并施加墨缚；长按期间玩家移动速度 ×0.6。
 * 每次攻击调用 swing 广播，供所有客户端播放浮空剑劈砍姿态。
 */
public final class MojunCombat {
    private static final int INTERVAL_TICKS = 6;          // 0.3s
    private static final double RANGE = 15.0;
    private static final double COS_THRESHOLD = 0.85;     // 约 ±32° 朝向锥
    private static final int STATE_TIMEOUT_TICKS = 10;    // 客户端断报自动停止
    private static final Identifier SLOW_ID =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_hold_slow");
    private static final DustParticleOptions INK =
        new DustParticleOptions(0x161620, 1.0F);
    private static final DustParticleOptions SPRINT_INK =
        new DustParticleOptions(0x3A3E50, 0.8F);

    private static final Map<UUID, HoldState> HOLDING = new HashMap<>();

    private static final class HoldState {
        boolean sprinting;
        long lastSeen;
        long lastAttack = -INTERVAL_TICKS;
    }

    private MojunCombat() {}

    public static void onState(ServerPlayer sender, MojunNetwork.AttackState msg) {
        if (sender == null) return;
        if (msg.active()) {
            HoldState s = HOLDING.computeIfAbsent(sender.getUUID(), k -> new HoldState());
            s.sprinting = msg.sprinting();
            s.lastSeen = sender.level().getGameTime();
        } else {
            HOLDING.remove(sender.getUUID());
            clearSlow(sender);
        }
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        ServerLevel level = player.level();
        long now = level.getGameTime();
        HoldState state = HOLDING.get(id);
        boolean holding = player.getMainHandItem().getItem() instanceof MojunItem;
        boolean active = state != null && now - state.lastSeen < STATE_TIMEOUT_TICKS;
        if (!holding || !active) {
            if (state != null) HOLDING.remove(id);
            clearSlow(player);
            return;
        }
        applySlow(player);
        if (now - state.lastAttack < INTERVAL_TICKS) return;
        state.lastAttack = now;
        performAttack(player, level, state.sprinting);
    }

    private static void performAttack(ServerPlayer player, ServerLevel level, boolean sprinting) {
        ItemStack stack = player.getMainHandItem();
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        AABB area = new AABB(eye, eye.add(look.scale(RANGE))).inflate(RANGE * 0.6);
        int hits = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != player && e.isAlive())) {
            Vec3 to = target.getEyePosition().subtract(eye);
            double dist = to.length();
            if (dist > RANGE || dist < 0.1) continue;
            if (to.scale(1.0 / dist).dot(look) < COS_THRESHOLD) continue;
            target.hurtServer(level, level.damageSources().playerAttack(player), damage);
            target.addEffect(new MobEffectInstance(
                VampireEffects.INK_SLOW.getHolder().orElseThrow(), 100, 0, false, false));
            hits++;
        }
        stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        player.swing(InteractionHand.MAIN_HAND);   // 广播动画给附近所有客户端

        // 空中劈砍 / 冲刺时的水墨特效（服务端广播，所有视角可见）
        DustParticleOptions particle = sprinting ? SPRINT_INK : INK;
        Vec3 at = eye.add(look.scale(1.2)).add(new Vec3(0.0, -0.2, 0.0));
        level.sendParticles(particle, at.x, at.y, at.z, sprinting ? 28 : 16,
            0.45, 0.35, 0.45, 0.035);
        if (hits > 0) {
            Vec3 tip = eye.add(look.scale(3.0));
            level.sendParticles(particle, tip.x, tip.y, tip.z, 12, 0.5, 0.5, 0.5, 0.04);
        }
    }

    private static void applySlow(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (speed.getModifier(SLOW_ID) == null) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(
                SLOW_ID, -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));  // ×0.6
        }
    }

    private static void clearSlow(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SLOW_ID);
    }
}
