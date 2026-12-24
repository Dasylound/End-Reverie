package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 墨均：右键切换「御剑飞行」（创造式自由飞行 + 轻微惯性）。
 * 每累计飞行 10 格（三维实际位移）消耗 1 点耐久，不足 10 格的余数跨次飞行保留。
 * 再次右键退出飞行时清空摔落距离并免疫本次摔落伤害；切换武器/死亡/耐久耗尽自动退出。
 */
public final class MojunFlight {
    /** 每消耗 1 点耐久所需的飞行距离（格）。 */
    private static final double DISTANCE_PER_DURABILITY = 10.0;
    /** 水平速度平滑系数：越小惯性越强、松手滑行越久。 */
    private static final double INERTIA_BLEND = 0.32;
    /** 飞行撞击伤害直接取原版钻石长矛的 KineticWeapon 参数，保证同速度扣血完全一致。 */
    private static final ItemStack DIAMOND_SPEAR_REF = new ItemStack(Items.DIAMOND_SPEAR);

    private static final Map<UUID, FlightState> FLIGHTS = new HashMap<>();

    private static final class FlightState {
        boolean active;
        boolean savedMayfly;
        boolean fallImmune;
        double remainder;
        Vec3 lastPos = Vec3.ZERO;
        Vec3 lastVel = Vec3.ZERO;
    }

    private MojunFlight() {}

    public static boolean isFlying(Player player) {
        FlightState state = FLIGHTS.get(player.getUUID());
        return state != null && state.active;
    }

    /** 右键切换飞行；仅服务端执行状态切换，客户端返回 SUCCESS 以完成交互反馈。 */
    public static InteractionResult toggle(Player player, ItemStack stack) {
        if (player.level().isClientSide()) return InteractionResult.SUCCESS;
        // 创造模式原生就能飞，不接管其 abilities
        if (player.getAbilities().instabuild) return InteractionResult.SUCCESS;

        FlightState state = FLIGHTS.get(player.getUUID());
        if (state != null && state.active) {
            stop(player, true);
            return InteractionResult.SUCCESS;
        }
        if (!(stack.getItem() instanceof MojunItem)) return InteractionResult.PASS;

        if (state == null) {
            state = new FlightState();
            FLIGHTS.put(player.getUUID(), state);
        }
        state.active = true;
        state.fallImmune = false;
        state.lastPos = player.position();
        state.lastVel = Vec3.ZERO;
        Abilities abilities = player.getAbilities();
        state.savedMayfly = abilities.mayfly;
        abilities.mayfly = true;
        abilities.flying = true;
        player.onUpdateAbilities();
        player.resetFallDistance();
        if (player instanceof ServerPlayer serverPlayer) {
            MojunNetwork.broadcastFlight(serverPlayer, true);
        }
        return InteractionResult.SUCCESS;
    }

    /** 退出飞行：还原能力、清摔落距离；immuneFall 为真时免疫本次落地摔落。 */
    private static void stop(Player player, boolean immuneFall) {
        FlightState state = FLIGHTS.get(player.getUUID());
        if (state == null || !state.active) return;
        state.active = false;
        state.fallImmune = immuneFall;
        state.lastVel = Vec3.ZERO;
        Abilities abilities = player.getAbilities();
        abilities.flying = false;
        abilities.mayfly = state.savedMayfly;
        player.onUpdateAbilities();
        player.resetFallDistance();
        if (player instanceof ServerPlayer serverPlayer) {
            MojunNetwork.broadcastFlight(serverPlayer, false);
        }
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level().isClientSide()) return;
        FlightState state = FLIGHTS.get(player.getUUID());
        if (state == null) return;
        if (!state.active) {
            if (!state.fallImmune) FLIGHTS.remove(player.getUUID());
            return;
        }

        // 双手都没有墨均或已死亡：自动退出，避免卡在飞行状态
        InteractionHand hand = heldHand(player);
        if (hand == null || player.isDeadOrDying()) {
            stop(player, true);
            return;
        }
        ItemStack stack = player.getItemInHand(hand);

        // 水平速度平滑：保留上一 tick 的速度分量，形成惯性滑行
        Vec3 vel = player.getDeltaMovement();
        Vec3 smooth = new Vec3(
            Mth.lerp(INERTIA_BLEND, state.lastVel.x, vel.x),
            vel.y,
            Mth.lerp(INERTIA_BLEND, state.lastVel.z, vel.z));
        state.lastVel = smooth;
        player.setDeltaMovement(smooth);

        // 三维实际位移累计，每满 10 格扣 1 点耐久，余数保留
        Vec3 pos = player.position();
        state.remainder += pos.distanceTo(state.lastPos);
        state.lastPos = pos;
        while (state.remainder >= DISTANCE_PER_DURABILITY) {
            state.remainder -= DISTANCE_PER_DURABILITY;
            stack.hurtAndBreak(1, player, hand);
            if (stack.isEmpty()) {
                stop(player, true);
                return;
            }
        }

        // 飞行撞击：套用原版钻石长矛的KineticWeapon速度伤害公式
        if (player instanceof ServerPlayer serverPlayer) {
            checkFlightCollision(serverPlayer);
            // 每 20 tick 续报飞行状态，让中途进入追踪范围的玩家也能看到脚下升腾的白色粒子
            if (player.level().getGameTime() % 20 == 0) {
                MojunNetwork.broadcastFlight(serverPlayer, true);
            }
        }
    }

    /** 与 KineticWeapon.damageEntities 同公式：用当前飞行速度套钻石长矛参数，撞到对手即扣对应血量。 */
    private static void checkFlightCollision(ServerPlayer player) {
        KineticWeapon spear = DIAMOND_SPEAR_REF.getComponents().get(DataComponents.KINETIC_WEAPON);
        if (spear == null) return;

        Vec3 look = player.getLookAngle();
        double attackerSpeed = look.dot(KineticWeapon.getMotion(player));
        int ticks = spear.computeDamageUseDuration(); // 等价于长矛刺击完成时，跳过蓄力时长判定
        AABB box = player.getBoundingBox().inflate(0.5);
        for (LivingEntity target : player.level().getEntitiesOfClass(
                LivingEntity.class, box, e -> e != player && !e.isSpectator())) {
            if (player.wasRecentlyStabbed(target, spear.contactCooldownTicks())) continue;
            player.rememberStabbedEntity(target);

            double relativeSpeed = Math.max(0.0,
                attackerSpeed - look.dot(KineticWeapon.getMotion(target)));
            boolean canDamage = spear.damageConditions()
                .map(cond -> cond.test(ticks, attackerSpeed, relativeSpeed, 1.0F))
                .orElse(false);
            if (!canDamage) continue;

            float damage = (float) player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)
                + Mth.floor(relativeSpeed * spear.damageMultiplier());
            if (damage <= 0) continue;

            ServerLevel level = (ServerLevel) player.level();
            DamageSource source = new DamageSource(
                level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.SPEAR),
                player, player);
            target.hurtServer(level, source, damage);
        }
    }

    /** 飞行中或退出飞行后的首次摔落免疫。 */
    public static void onLivingFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        FlightState state = FLIGHTS.get(player.getUUID());
        if (state == null || (!state.active && !state.fallImmune)) return;
        event.setDistance(0.0);
        event.setDamageMultiplier(0.0F);
        player.resetFallDistance();
        if (!state.active) state.fallImmune = false;
    }

    /** 死亡时强制还原 abilities 并清理状态，避免复活后卡飞行。 */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        FlightState state = FLIGHTS.remove(player.getUUID());
        if (state == null || !state.active) return;
        Abilities abilities = player.getAbilities();
        abilities.flying = false;
        abilities.mayfly = state.savedMayfly;
        player.onUpdateAbilities();
        if (player instanceof ServerPlayer serverPlayer) {
            MojunNetwork.broadcastFlight(serverPlayer, false);
        }
    }

    private static InteractionHand heldHand(Player player) {
        if (player.getMainHandItem().getItem() instanceof MojunItem) return InteractionHand.MAIN_HAND;
        if (player.getOffhandItem().getItem() instanceof MojunItem) return InteractionHand.OFF_HAND;
        return null;
    }
}
