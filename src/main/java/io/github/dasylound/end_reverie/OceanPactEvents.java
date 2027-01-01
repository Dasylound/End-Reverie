package io.github.dasylound.end_reverie;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.LogicalSide;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 海洋庇佑契约：
 * - 拥有海洋庇佑的玩家不会被海龙、海妖（图洛美罗）、溺尸、守卫者主动攻击；
 * - 若玩家主动攻击了其中某只生物，该生物会在一段时间内反击该玩家；
 * - 空手可掀起与海龙相同的巨浪：默认右键（仅海洋庇护时），
 *   同时佩戴灾厄之子护符时默认 J 键，也可在原版按键绑定界面自定义。
 */
public final class OceanPactEvents {
    /** 被玩家激怒的生物 UUID -> 允许反击的截止毫秒时间戳 */
    private static final Map<UUID, Long> PROVOKED = new HashMap<>();
    private static final long PROVOKE_MS = 60_000L;
    /** 玩家 UUID -> 巨浪冷却截止毫秒时间戳 */
    private static final Map<UUID, Long> WAVE_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> LAST_WAVE_TICK = new HashMap<>();
    private static final long WAVE_COOLDOWN_MS = 3_000L;
    /** 客户端按键绑定模式：该玩家是否把「空手右键」交给巨浪（未同步时按旧行为：未戴护符即允许） */
    private static final Map<UUID, Boolean> RIGHT_CLICK_WAVE = new HashMap<>();
    /** 海洋庇护：水中移速 +50%（乘法总加成，最终速度 ×1.5） */
    private static final Identifier WATER_SPEED_ID =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "ocean_attunement_water_speed");
    private static final AttributeModifier WATER_SPEED_MODIFIER =
        new AttributeModifier(WATER_SPEED_ID, 0.50D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private OceanPactEvents() {}

    /**
     * 每 tick 维护海洋庇护的水中加速：拥有庇佑且浸在水中时挂上 +50% 移速的临时属性修饰符，
     * 离水或失去庇佑时立刻撤销（临时修饰符不写入玩家 NBT，服务端改动会由原版属性同步包下发客户端）。
     */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.side() != LogicalSide.SERVER) return;
        Player player = event.player();
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean inWater = player.isInWater() && OceanAttunementPermanent.hasAttunement(player);
        if (inWater) {
            if (!speed.hasModifier(WATER_SPEED_ID)) {
                speed.addTransientModifier(WATER_SPEED_MODIFIER);
            }
        } else if (speed.hasModifier(WATER_SPEED_ID)) {
            speed.removeModifier(WATER_SPEED_ID);
        }
    }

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

    /** 客户端同步：该玩家的空手右键是否交给巨浪（自定义键绑定后为 false） */
    public static void setRightClickWaveEnabled(ServerPlayer player, boolean enabled) {
        if (player == null) return;
        RIGHT_CLICK_WAVE.put(player.getUUID(), enabled);
    }

    /** 玩家退出时清理按键模式缓存 */
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        RIGHT_CLICK_WAVE.remove(event.getEntity().getUUID());
    }

    /** 服务端：是否允许由空手右键交互路径触发巨浪 */
    private static boolean rightClickWaveEnabled(Player player) {
        if (player == null) return false;
        Boolean mode = RIGHT_CLICK_WAVE.get(player.getUUID());
        return mode != null ? mode : !Accessories.canUseAmulet(player);
    }

    /**
     * 空手右键空气（仅客户端 post）：仅在右键归巨浪使用时发自定义包给服务端。
     * 注意 Forge 只在「准星 HitResult 为 MISS 且该手为空」时才 post RightClickEmpty。
     * 准星指向方块或实体时不在这里处理：由 BlockUseWaveMixin / EntityInteractWaveMixin
     * 在服务端等原版交互执行完后确认“这次右键没有产生实际交互（返回 PASS）”才掀巨浪，
     * 因此打开箱子、开关门等有效交互不会触发。
     */
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        if (!event.getLevel().isClientSide()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!CalamityAmuletClient.isRightClickWaveMode()) return;
        OceanWaveNetwork.sendCast();
    }

    /** 服务端：方块 / 实体交互结束且未消耗右键时由 Mixin 调用 */
    public static void tryCastFromServerInteraction(ServerPlayer player, InteractionHand hand) {
        if (!rightClickWaveEnabled(player)) return;
        tryCast(player, hand);
    }

    /** 服务端收到客户端巨浪快捷键请求（自定义键 / 默认 J 键） */
    public static void tryCastFromPacket(ServerPlayer player) {
        if (player == null) return;
        tryCast(player, InteractionHand.MAIN_HAND);
    }

    /** 服务端 RightClickItem 兜底（部分交互路径） */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!rightClickWaveEnabled(event.getEntity())) return;
        tryCast(event.getEntity(), event.getHand());
    }

    private static void tryCast(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return;
        if (player.isSpectator()) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return;
        if (!OceanAttunementPermanent.hasAttunement(player)) return;
        long now = System.currentTimeMillis();
        UUID id = player.getUUID();
        Long until = WAVE_COOLDOWN.get(id);
        if (until != null && until > now) return;
        long gameTime = level.getGameTime();
        if (Long.valueOf(gameTime).equals(LAST_WAVE_TICK.get(id))) return; // 同一次右键只触发一次
        LAST_WAVE_TICK.put(id, gameTime);
        WAVE_COOLDOWN.put(id, now + WAVE_COOLDOWN_MS);
        OceanWave.cast(level, player);
    }
}
