package io.github.dasylound.end_reverie;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 海洋庇佑契约：
 * - 拥有海洋庇佑的玩家不会被海龙、海妖（图洛美罗）、溺尸、守卫者主动攻击；
 * - 若玩家主动攻击了其中某只生物，该生物会在一段时间内反击该玩家；
 * - 空手右键（主手/副手皆空）可掀起与海龙相同的巨浪。
 */
public final class OceanPactEvents {
    /** 被玩家激怒的生物 UUID -> 允许反击的截止毫秒时间戳 */
    private static final Map<UUID, Long> PROVOKED = new HashMap<>();
    private static final long PROVOKE_MS = 60_000L;
    /** 玩家 UUID -> 巨浪冷却截止毫秒时间戳 */
    private static final Map<UUID, Long> WAVE_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> LAST_WAVE_TICK = new HashMap<>();
    private static final long WAVE_COOLDOWN_MS = 3_000L;

    private OceanPactEvents() {}

    /** 契约覆盖的海洋生物：海龙、海妖（图洛美罗）、溺尸、守卫者（含远古守卫者） */
    public static boolean isOceanCreature(LivingEntity entity) {
        if (entity == null) return false;
        EntityType<?> type = entity.getType();
        return type == EndReverie.OGNA.get()
            || type == EndReverie.TULOMERO.get()
            || type == EntityType.DROWNED
            || type == EntityType.GUARDIAN
            || type == EntityType.ELDER_GUARDIAN;
    }

    /** 玩家拥有海洋庇佑且该生物尚未被其激怒时，不主动攻击该玩家 */
    public static boolean isProtected(Player player, LivingEntity monster) {
        if (!OceanAttunementPermanent.hasAttunement(player)) return false;
        if (monster == null) return true;
        Long until = PROVOKED.get(monster.getUUID());
        return until == null || until < System.currentTimeMillis();
    }

    /** 玩家实际打伤了海洋生物 → 只让这只生物获得反击权 */
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        LivingEntity victim = event.getEntity();
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (!OceanAttunementPermanent.hasAttunement(player)) return;
        if (!isOceanCreature(victim)) return;
        PROVOKED.put(victim.getUUID(), System.currentTimeMillis() + PROVOKE_MS);
    }

    /** 目标变更拦截：海洋生物不得主动锁定受保护的玩家；Predicate 返回 true 表示取消事件 */
    public static boolean onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()) return false;
        LivingEntity attacker = event.getEntity();
        if (!isOceanCreature(attacker)) return false;
        if (!(event.getNewTarget() instanceof Player player)) return false;
        return isProtected(player, attacker);
    }

    /** 攻击兜底：即使目标已锁定，也不得伤害尚未被激怒的受保护玩家；Predicate 返回 true 表示取消事件 */
    public static boolean onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()) return false;
        if (!(event.getEntity() instanceof Player player)) return false;
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) return false;
        if (!isOceanCreature(attacker)) return false;
        return isProtected(player, attacker);
    }

    /**
     * 空手右键空气（仅客户端 post）：发自定义包给服务端。
     * 注意 Forge 只在「主手空 且 准星 HitResult 为 MISS」时才 post RightClickEmpty，
     * 因此准星指向末影守卫等实体或方块时不会触发，需靠下面两个入口补齐。
     */
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        if (!event.getLevel().isClientSide()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        OceanWaveNetwork.sendToServer();
    }

    /** 准星指向实体（如末影守卫）时：空手右键同样可掀起巨浪，且不取消原交互 */
    public static boolean onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return false;
        if (event.getLevel().isClientSide()) {
            OceanWaveNetwork.sendToServer();
        } else {
            tryCast(event.getEntity(), event.getHand());
        }
        return false;
    }

    /** 准星指向方块时：空手右键同样可掀起巨浪，且不取消原交互 */
    public static boolean onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return false;
        if (event.getLevel().isClientSide()) {
            OceanWaveNetwork.sendToServer();
        } else {
            tryCast(event.getEntity(), event.getHand());
        }
        return false;
    }

    /** 服务端收到客户端巨浪请求 */
    public static void tryCastFromPacket(ServerPlayer player) {
        if (player == null) return;
        tryCast(player, InteractionHand.MAIN_HAND);
    }

    /** 服务端 RightClickItem 兜底（部分交互路径） */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        tryCast(event.getEntity(), event.getHand());
    }

    private static void tryCast(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            System.out.println("[OceanWave] right-click ignored: hand not empty");
            return;
        }
        if (!OceanAttunementPermanent.hasAttunement(player)) {
            System.out.println("[OceanWave] right-click ignored: no attunement");
            return;
        }
        long now = System.currentTimeMillis();
        UUID id = player.getUUID();
        Long until = WAVE_COOLDOWN.get(id);
        if (until != null && until > now) return;
        long gameTime = level.getGameTime();
        if (Long.valueOf(gameTime).equals(LAST_WAVE_TICK.get(id))) return; // 同一次右键只触发一次
        LAST_WAVE_TICK.put(id, gameTime);
        WAVE_COOLDOWN.put(id, now + WAVE_COOLDOWN_MS);
        System.out.println("[OceanWave] cast at x=" + player.getX() + " y=" + player.getY()
            + " z=" + player.getZ() + " yaw=" + player.getYRot());
        OceanWave.cast(level, player);
    }
}
