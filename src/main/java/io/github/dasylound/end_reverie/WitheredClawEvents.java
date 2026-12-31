package io.github.dasylound.end_reverie;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.jspecify.annotations.Nullable;

/**
 * 葬枯枝爪机制：
 * - 基础 7 点近战伤害，无耐久；左键命中 20% 概率在目标处召出枯树，
 *   生成瞬间对 5×5 范围造成 20 点伤害（召唤者免伤），枯树 5 秒后消散。
 * - 右键（5 秒冷却）：对瞄准目标从地下伸出枯手骨，造成 10 点伤害并禁锢 3 秒。
 * - 枯木龙吟：场上存在枯树时右键，枯树方向再伸出第二只枯手骨，
 *   两只手骨交织成枯藤，枯树化作木龙自敌人头顶降下造成 50 点伤害。
 */
public final class WitheredClawEvents {

    public static final float BASIC_DAMAGE = 7.0F;
    public static final float TREE_AOE_DAMAGE = 20.0F;
    public static final float HAND_DAMAGE = 10.0F;
    public static final float DRAGON_DAMAGE = 50.0F;
    public static final float DRAGON_SUSTAINED_DAMAGE = 10.0F;
    private static final float TREE_CHANCE = 0.20F;
    private static final int ROOT_TICKS = 60;             // 3 秒
    private static final int SKILL_COOLDOWN_TICKS = 100;  // 5 秒
    private static final double TREE_SEARCH_RANGE = 24.0D;
    private static final double AIM_RANGE = 32.0D;

    private static final Map<UUID, Long> COOLDOWN_UNTIL = new HashMap<>();
    private static final Map<UUID, RootState> ROOTED = new HashMap<>();

    private record RootState(Vec3 pos, long expireTick, UUID ownerUuid) {}

    private WitheredClawEvents() {}

    /** 左键近战：锁 7 点伤害并按 20% 概率召出枯树。 */
    public static void onLivingHurt(LivingHurtEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (!(attacker instanceof Player player) || !(player.level() instanceof ServerLevel level)) return;
        if (event.getSource().getDirectEntity() != player
            || event.getSource().is(DamageTypeTags.IS_PROJECTILE)) return;
        if (!player.getMainHandItem().is(EndReverie.WITHERED_BRANCH_CLAW.get())) return;
        if (EndermanServantEntity.isOwnedServantOf(event.getEntity(), player.getUUID())) return;

        event.setAmount(BASIC_DAMAGE);
        if (event.getEntity() instanceof LivingEntity target && target != player
            && level.getRandom().nextFloat() < TREE_CHANCE) {
            summonTree(level, player, target);
        }
    }

    /** 枯树生成：5×5 范围 20 点伤害，绝不伤及召唤者自身，100 tick 后消散。 */
    private static void summonTree(ServerLevel level, Player player, LivingEntity target) {
        Vec3 pos = target.position();
        WitheredEffectEntity tree = new WitheredEffectEntity(
            level, WitheredEffectEntity.KIND_TREE, pos, player, target);
        level.addFreshEntity(tree);

        AABB box = new AABB(pos.x - 2.5D, pos.y - 2.0D, pos.z - 2.5D,
            pos.x + 2.5D, pos.y + 3.0D, pos.z + 2.5D);
        EndermanServantEntity.withOwnerDamage(player.getUUID(), () -> {
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box)) {
                if (victim == player || !victim.isAlive() || victim.isInvulnerable()) continue;
                if (EndermanServantEntity.isOwnedServantOf(victim, player.getUUID())) continue;
                victim.hurtServer(level, level.damageSources().magic(), TREE_AOE_DAMAGE);
            }
        });
        level.playSound(null, pos.x, pos.y, pos.z,
            SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.9F, 0.75F);
        EndReverie.logInfo("[WitheredClaw] tree summoned at=" + pos + " aoe=20 5x5");
    }

    /** 右键：枯手骨按住瞄准目标；若场上有枯树，触发「枯木龙吟」连携。 */
    public static boolean onRightClick(Level level, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel serverLevel)) return true;
        long now = serverLevel.getGameTime();
        COOLDOWN_UNTIL.entrySet().removeIf(e -> e.getValue() <= now);
        if (COOLDOWN_UNTIL.containsKey(player.getUUID())) return true;

        LivingEntity target = findAimedTarget(serverLevel, player);
        if (target == null || EndermanServantEntity.isOwnedServantOf(target, player.getUUID())) return true;

        COOLDOWN_UNTIL.put(player.getUUID(), now + SKILL_COOLDOWN_TICKS);
        player.getCooldowns().addCooldown(EndReverie.id("withered_branch_claw"),
            (int) SKILL_COOLDOWN_TICKS);

        Vec3 targetPos = target.position();
        // 第一只枯手骨：从目标脚下伸出，10 点伤害 + 3 秒无法移动
        WitheredEffectEntity handEntity = new WitheredEffectEntity(
            serverLevel, WitheredEffectEntity.KIND_HAND, targetPos, player, target);
        serverLevel.addFreshEntity(handEntity);
        target.hurtServer(serverLevel, serverLevel.damageSources().magic(), HAND_DAMAGE);
        ROOTED.put(target.getUUID(), new RootState(targetPos, now + ROOT_TICKS, player.getUUID()));

        // 场上存在枯树：枯木龙吟
        WitheredEffectEntity tree = findActiveTree(serverLevel, player, targetPos);
        if (tree != null) {
            triggerWoodDragonChant(serverLevel, player, target, tree);
        }
        serverLevel.playSound(null, targetPos.x, targetPos.y, targetPos.z,
            SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.PLAYERS, 0.9F, 0.85F);
        EndReverie.logInfo("[WitheredClaw] hand root target=" + target.getName()
            + " dmg=10 root=3s combo=" + (tree != null));
        return true;
    }

    /** 寻找场上由玩家召唤、仍在 5 秒存续期内的枯树（离目标最近的一棵）。 */
    private static @Nullable WitheredEffectEntity findActiveTree(
        ServerLevel level, Player player, Vec3 targetPos) {
        WitheredEffectEntity best = null;
        double bestDist = TREE_SEARCH_RANGE;
        for (WitheredEffectEntity e : level.getEntitiesOfClass(
            WitheredEffectEntity.class, player.getBoundingBox().inflate(TREE_SEARCH_RANGE))) {
            if (e.getKind() != WitheredEffectEntity.KIND_TREE || !e.isAlive()) continue;
            if (e.getOwner() != player) continue;
            double d = e.position().distanceTo(targetPos);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    /** 枯木龙吟：枯树方向第二只手骨 → 双骨交织成枯藤 → 枯树化木龙自头顶降下 50 伤。 */
    private static void triggerWoodDragonChant(
        ServerLevel level, Player player, LivingEntity target, WitheredEffectEntity tree) {
        Vec3 treePos = tree.position();
        Vec3 targetPos = target.position();

        // 枯树方向额外释放的枯手骨
        WitheredEffectEntity secondHand = new WitheredEffectEntity(
            level, WitheredEffectEntity.KIND_HAND, treePos, player, target);
        level.addFreshEntity(secondHand);
        // 两只手骨之间的枯藤
        Vec3 mid = treePos.add(targetPos).scale(0.5D);
        WitheredEffectEntity vine = new WitheredEffectEntity(
            level, WitheredEffectEntity.KIND_VINE, mid, player, target);
        level.addFreshEntity(vine);

        // 枯树化作木龙，从敌人头顶降下
        tree.discard();
        WitheredEffectEntity dragon = new WitheredEffectEntity(
            level, WitheredEffectEntity.KIND_DRAGON, targetPos, player, target);
        level.addFreshEntity(dragon);

        player.displayClientMessage(
            Component.literal("枯木龙吟！").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
        EndReverie.logInfo("[WitheredClaw] 枯木龙吟 triggered! tree=" + treePos + " target=" + target.getName());
    }

    /** 木龙触地：最近目标 50 伤（召唤者免伤），周围敌人整段钻地期间无法移动。 */
    public static void onDragonImpact(WitheredEffectEntity dragon) {
        if (!(dragon.level() instanceof ServerLevel level)) return;
        dragon.playDragonImpactEffects();
        // 震动改由木龙实体逐 tick 续发，从入地第一刻持续到整条龙彻底消失
        LivingEntity owner = dragon.getOwner();
        LivingEntity target = null;
        long rootUntil = level.getGameTime() + WitheredEffectEntity.DRAGON_BURROW_TICKS;
        for (LivingEntity e : level.getEntitiesOfClass(
            LivingEntity.class, new AABB(dragon.position().add(-5.0D, -3.0D, -5.0D),
                dragon.position().add(5.0D, 7.0D, 5.0D)))) {
            if (e == owner || !e.isAlive() || e.isInvulnerable()) continue;
            if (owner != null && EndermanServantEntity.isOwnedServantOf(e, owner.getUUID())) continue;
            ROOTED.put(e.getUUID(), new RootState(e.position(), rootUntil,
                owner == null ? e.getUUID() : owner.getUUID()));
            if (target == null || e.position().distanceToSqr(dragon.position())
                < target.position().distanceToSqr(dragon.position())) {
                target = e;
            }
        }
        final LivingEntity impactTarget = target;
        if (impactTarget != null) {
            EndermanServantEntity.withOwnerDamage(
                owner == null ? null : owner.getUUID(),
                () -> impactTarget.hurtServer(level, level.damageSources().magic(), DRAGON_DAMAGE));
            EndReverie.logInfo("[WitheredClaw] dragon impact 50 dmg -> " + target.getName()
                + " rooted=" + WitheredEffectEntity.DRAGON_BURROW_TICKS + " ticks");
        }
    }

    /** 木龙下坠/钻地期间持续出伤：每 0.5 秒对接触点周围敌人额外造成 10 点伤害（召唤者免伤）。 */
    public static void onDragonSustainedDamage(WitheredEffectEntity dragon) {
        if (!(dragon.level() instanceof ServerLevel level)) return;
        Vec3 center = dragon.getImpactPos();
        if (center == null) center = dragon.position();
        final Vec3 damageCenter = center;
        LivingEntity owner = dragon.getOwner();
        EndermanServantEntity.withOwnerDamage(owner == null ? null : owner.getUUID(), () -> {
            for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class, new AABB(damageCenter.add(-5.0D, -3.0D, -5.0D),
                    damageCenter.add(5.0D, 7.0D, 5.0D)))) {
                if (e == owner || !e.isAlive() || e.isInvulnerable()) continue;
                if (owner != null && EndermanServantEntity.isOwnedServantOf(e, owner.getUUID())) continue;
                e.hurtServer(level, level.damageSources().magic(), DRAGON_SUSTAINED_DAMAGE);
            }
        });
    }

    /** 准星射线 + 宽容判定寻找瞄准的生物（32 格内，排除自身）。 */
    private static @Nullable LivingEntity findAimedTarget(ServerLevel level, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(AIM_RANGE));
        LivingEntity best = null;
        double bestDist = AIM_RANGE;
        for (LivingEntity e : level.getEntitiesOfClass(
            LivingEntity.class, player.getBoundingBox().inflate(AIM_RANGE))) {
            if (e == player || !e.isAlive() || e.isInvulnerable() || e.isAlliedTo(player)) continue;
            if (EndermanServantEntity.isOwnedServantOf(e, player.getUUID())) continue;
            java.util.Optional<Vec3> hit = e.getBoundingBox().clip(eye, end);
            if (hit.isEmpty()) continue;
            double d = eye.distanceTo(hit.get());
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    /** 玩家被禁锢：服务端权威逐 tick 锁回原位，杜绝客户端移动包覆盖。 */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (!(player.level() instanceof ServerLevel level)) return;
        RootState state = ROOTED.get(player.getUUID());
        if (state == null) return;
        if (!player.isAlive() || level.getGameTime() > state.expireTick()) {
            ROOTED.remove(player.getUUID());
            return;
        }
        player.setDeltaMovement(Vec3.ZERO);
        ((ServerPlayer) player).connection.teleport(state.pos().x, state.pos().y, state.pos().z,
            player.getYRot(), player.getXRot());
    }

    /** 非玩家生物被禁锢：每 tick 钉在原地。 */
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living instanceof Player || living.level().isClientSide()) return;
        RootState state = ROOTED.get(living.getUUID());
        if (state == null) return;
        if (!living.isAlive() || living.level().getGameTime() > state.expireTick()) {
            ROOTED.remove(living.getUUID());
            return;
        }
        living.setPos(state.pos());
        living.setDeltaMovement(Vec3.ZERO);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        COOLDOWN_UNTIL.remove(uuid);
        ROOTED.remove(uuid);
        ROOTED.entrySet().removeIf(e -> e.getValue().ownerUuid().equals(uuid));
    }
}
