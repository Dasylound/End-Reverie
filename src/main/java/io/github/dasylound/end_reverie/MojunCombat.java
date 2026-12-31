package io.github.dasylound.end_reverie;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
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
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 墨均服务端战斗（天顶剑式）：长按每 0.3s 锁定 15 格内最多 3 个目标，
 * 广播目标 ID 与随机入刺侧角，客户端把剑渲染成从目标任意一侧穿刺贯穿；
 * 消耗耐久、施加墨缚、撒亮色墨痕。长按期间移动速度 ×0.85，并附带 30% 免伤
 * 与墨色护体粒子（「墨甲」）。死亡消息走自定义 damage type「墨均裁决」。
 */
public final class MojunCombat {
    private static final int INTERVAL_TICKS = 6;
    private static final double RANGE = 15.0;
    private static final double COS_THRESHOLD = 0.85;
    private static final int STATE_TIMEOUT_TICKS = 10;
    private static final int SWORDS = 3;
    private static final float GUARD_MULTIPLIER = 0.70F;
    private static final Identifier SLOW_ID =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_hold_slow");
    private static final Identifier VERDICT_TYPE =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "mojun_verdict");
    private static final DustParticleOptions INK =
        new DustParticleOptions(0x5A6076, 1.0F);
    private static final DustParticleOptions SPRINT_INK =
        new DustParticleOptions(0x9AA6C0, 0.9F);
    private static final DustParticleOptions GUARD_INK =
        new DustParticleOptions(0x3A4056, 1.1F);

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
        // 墨甲：长按减速期间绕身撒墨色护体粒子，让黑色效果成为看得见的防御态
        if (now % 4 == 0) {
            level.sendParticles(GUARD_INK, player.getX(), player.getY() + 1.0, player.getZ(),
                6, 0.42, 0.85, 0.42, 0.02);
        }
        if (now - state.lastAttack < INTERVAL_TICKS) return;
        state.lastAttack = now;
        performVerdict(player, level, state.sprinting);
    }

    /** 长按减速（墨甲）期间受到的伤害降低 30%。 */
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isGuarded(player)) return;
        event.setAmount(event.getAmount() * GUARD_MULTIPLIER);
    }

    private static boolean isGuarded(ServerPlayer player) {
        if (!(player.getMainHandItem().getItem() instanceof MojunItem)) return false;
        HoldState state = HOLDING.get(player.getUUID());
        return state != null
            && player.level().getGameTime() - state.lastSeen < STATE_TIMEOUT_TICKS;
    }

    private static void performVerdict(ServerPlayer player, ServerLevel level, boolean sprinting) {
        ItemStack stack = player.getMainHandItem();
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        AABB area = new AABB(eye, eye.add(look.scale(RANGE))).inflate(RANGE * 0.6);

        List<LivingEntity> targets = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != player && e.isAlive()
                    && !EndermanServantEntity.isOwnedServantOf(e, player.getUUID()))) {
            Vec3 to = e.getEyePosition().subtract(eye);
            double dist = to.length();
            if (dist > RANGE || dist < 0.1) continue;
            if (to.scale(1.0 / dist).dot(look) < COS_THRESHOLD) continue;
            targets.add(e);
        }
        targets.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
        while (targets.size() > SWORDS) targets.remove(targets.size() - 1);

        DamageSource source = verdictSource(level, player);
        float[] dirs = new float[SWORDS * 3];
        int[] ids = new int[SWORDS];
        float[] angles = new float[SWORDS];
        float rot = (float) Math.toRadians(-player.getYRot());   // 世界方向 -> 实体局部方向
        for (int i = 0; i < SWORDS; i++) {
            Vec3 dir;
            if (i < targets.size()) {
                dir = targets.get(i).position().subtract(player.position()).normalize();
                ids[i] = targets.get(i).getId();
            } else {
                // 目标不足时沿视线扇面散布，保证三剑都从四面八方冲出
                float a = (i - targets.size() + 1) * 0.55F;
                dir = new Vec3(look.x + Math.sin(a) * 0.7, 0.25 + Math.cos(a) * 0.35, look.z + Math.cos(a) * 0.7).normalize();
                ids[i] = -1;
            }
            // 每把剑从目标的任意水平方位穿刺进来
            angles[i] = (float) (Math.random() * Math.PI * 2.0);
            Vec3 local = dir.yRot(rot);
            dirs[i * 3] = (float) local.x;
            dirs[i * 3 + 1] = (float) local.y;
            dirs[i * 3 + 2] = (float) local.z;
        }
        MojunNetwork.broadcastWave(player, new MojunNetwork.VerdictWave(player.getId(), dirs, ids, angles));

        for (LivingEntity target : targets) {
            target.hurtServer(level, source, damage);
            target.addEffect(new MobEffectInstance(
                VampireEffects.INK_SLOW.getHolder().orElseThrow(), 100, 0, false, false));
            Vec3 at = target.position().add(0.0, 1.0, 0.0);
            level.sendParticles(sprinting ? SPRINT_INK : INK, at.x, at.y, at.z,
                sprinting ? 22 : 14, 0.45, 0.45, 0.45, 0.05);
        }
        stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        player.swing(InteractionHand.MAIN_HAND);

        Vec3 at = eye.add(look.scale(1.2)).add(new Vec3(0.0, -0.2, 0.0));
        level.sendParticles(sprinting ? SPRINT_INK : INK, at.x, at.y, at.z,
            sprinting ? 40 : 24, 0.50, 0.40, 0.50, 0.04);
    }

    private static DamageSource verdictSource(ServerLevel level, ServerPlayer player) {
        Holder<DamageType> holder = level.registryAccess()
            .lookupOrThrow(Registries.DAMAGE_TYPE)
            .get(net.minecraft.resources.ResourceKey.create(Registries.DAMAGE_TYPE, VERDICT_TYPE))
            .map(h -> (Holder<DamageType>) h).orElse(null);
        if (holder == null) return level.damageSources().playerAttack(player);
        return new DamageSource(holder, player, player);
    }

    /** 非玩家生物被裁决时给击杀者一条消息；玩家死亡界面由自定义 damage type 的 lang 键处理。 */
    public static void onDeath(LivingDeathEvent event) {
        if (!"mojun_verdict".equals(event.getSource().getMsgId())) return;
        if (event.getEntity() instanceof ServerPlayer) return;
        if (event.getSource().getEntity() instanceof ServerPlayer killer) {
            killer.sendSystemMessage(Component.literal(
                event.getEntity().getDisplayName().getString() + " 被【墨均】裁决了"));
            // 成功裁决怪物后，墨均回复 3 点耐久
            ItemStack sword = killer.getMainHandItem();
            if (sword.getItem() instanceof MojunItem) {
                sword.setDamageValue(Math.max(0, sword.getDamageValue() - 3));
            }
        }
    }

    private static void applySlow(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (speed.getModifier(SLOW_ID) == null) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(
                SLOW_ID, -0.15, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void clearSlow(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SLOW_ID);
    }
}
