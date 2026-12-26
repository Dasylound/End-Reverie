package io.github.dasylound.end_reverie;

import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * 弹反长钺机制：
 * - 右键格挡期间被击中：完全反弹此次伤害给攻击者，自身跃起至四格高（约 4 格弹道）
 * - 左键在距地 3 格及以上高度命中：触发风爆，下一次攻击伤害 +5（最多累计 +25），回 1 点血（次数无上限）
 */
public final class ParryHalberdEvents {

    private static final String WIND_BONUS_KEY = "end_reverie_parry_wind_bonus";
    private static final int MAX_WIND_BONUS = 25;
    private static final int WIND_BONUS_PER_TRIGGER = 5;
    private static final double WIND_TRIGGER_HEIGHT = 3.0D;
    /** 起跳初速：重力 0.08 下约跃起 4 格 */
    private static final double PARRY_LEAP_SPEED = 0.88D;
    /** 风爆弹起初速：复刻原版风爆附魔的升空手感，可连续空中触发持续爬升 */
    private static final double WIND_BURST_LAUNCH_SPEED = 1.35D;
    /** 手持长钺免疫的摔落高度上限（格） */
    private static final double FALL_IMMUNE_DISTANCE = 20.0D;

    private ParryHalberdEvents() {}

    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof Player player && player.level() instanceof ServerLevel level) {
            // 右键格挡中：完全反弹本次伤害并跃起
            if (player.isUsingItem()
                && player.getUseItem().is(EndReverie.PARRY_HALBERD.get())
                && event.getSource().getEntity() instanceof Entity attacker
                && attacker != player) {
                float reflected = event.getAmount();
                event.setAmount(0.0F);
                if (attacker.isAlive()) {
                    attacker.hurtServer(level, level.damageSources().playerAttack(player), reflected);
                }
                player.setDeltaMovement(player.getDeltaMovement().x, PARRY_LEAP_SPEED,
                    player.getDeltaMovement().z);
                player.fallDistance = 0.0F;
                player.releaseUsingItem();
                spawnWindBurst(level, player.getBoundingBox().getCenter(), 22);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.9F, 1.1F);
                return;
            }
        }

        // 左键近战命中：先结算已累积的下次攻击加伤，再判定高空风爆
        Entity attacker = event.getSource().getEntity();
        if (!(attacker instanceof Player player) || !(player.level() instanceof ServerLevel level)) return;
        if (event.getSource().getDirectEntity() != player
            || event.getSource().is(DamageTypeTags.IS_PROJECTILE)) return;
        ItemStack weapon = player.getMainHandItem();
        if (!weapon.is(EndReverie.PARRY_HALBERD.get())) return;

        int bonus = player.getPersistentData().getInt(WIND_BONUS_KEY).orElse(0);
        if (bonus > 0) {
            event.setAmount(event.getAmount() + bonus);
            player.getPersistentData().putInt(WIND_BONUS_KEY, 0);
        }

        if (heightAboveGround(player) >= WIND_TRIGGER_HEIGHT) {
            int next = Math.min(MAX_WIND_BONUS,
                player.getPersistentData().getInt(WIND_BONUS_KEY).orElse(0) + WIND_BONUS_PER_TRIGGER);
            player.getPersistentData().putInt(WIND_BONUS_KEY, next);
            player.heal(1.0F);
            triggerWindBurst(level, player);
        }
    }

    /** 原版风爆附魔同款爆炸：半径 3.5、击退倍率 1.5、风爆粒子与音效，并把玩家向上弹起。 */
    private static void triggerWindBurst(ServerLevel level, Player player) {
        Vec3 center = player.getBoundingBox().getCenter();
        Optional<HolderSet<net.minecraft.world.level.block.Block>> immuneBlocks =
            level.registryAccess().lookupOrThrow(Registries.BLOCK)
                .get(BlockTags.BLOCKS_WIND_CHARGE_EXPLOSIONS)
                .map(set -> (HolderSet<net.minecraft.world.level.block.Block>) set);
        SimpleExplosionDamageCalculator calc = new SimpleExplosionDamageCalculator(
            true, false, Optional.of(1.5F), immuneBlocks);
        level.explode(player, null, calc, center.x, center.y, center.z, 3.5F, false,
            Level.ExplosionInteraction.TRIGGER,
            ParticleTypes.GUST_EMITTER_LARGE, ParticleTypes.GUST_EMITTER_SMALL,
            WeightedList.of(), SoundEvents.BREEZE_WIND_CHARGE_BURST);
        player.setDeltaMovement(player.getDeltaMovement().x, WIND_BURST_LAUNCH_SPEED,
            player.getDeltaMovement().z);
        player.fallDistance = 0.0F;
    }

    /** 主手或副手拿着弹反长钺时，免疫 20 格以内的摔落伤害。 */
    public static void onLivingFall(LivingFallEvent event) {
        if (event.getDistance() > FALL_IMMUNE_DISTANCE) return;
        LivingEntity living = event.getEntity();
        if (living.getMainHandItem().is(EndReverie.PARRY_HALBERD.get())
            || living.getOffhandItem().is(EndReverie.PARRY_HALBERD.get())) {
            event.setDamageMultiplier(0.0F);
        }
    }

    /** 计算玩家脚底距下方最近实心方块的高度（格）。 */
    private static double heightAboveGround(Player player) {
        Level level = player.level();
        BlockPos pos = player.blockPosition();
        for (int dy = 0; dy <= 24; dy++) {
            BlockPos p = pos.offset(0, -dy, 0);
            if (level.getBlockState(p).isSolid()) {
                return player.getY() - (p.getY() + 1);
            }
        }
        return 0.0D;
    }

    /** 风爆粒子：向外扩散的疾风与白色气流。 */
    private static void spawnWindBurst(Level level, Vec3 center, int count) {
        for (int i = 0; i < count; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = 0.25D + level.getRandom().nextDouble() * 0.8D;
            double speed = 0.4D + level.getRandom().nextDouble() * 0.8D;
            level.addParticle(ParticleTypes.SMALL_GUST,
                center.x + Math.cos(angle) * radius,
                center.y + (level.getRandom().nextDouble() - 0.5D) * 1.2D,
                center.z + Math.sin(angle) * radius,
                Math.cos(angle) * speed, 0.1D + level.getRandom().nextDouble() * 0.35D,
                Math.sin(angle) * speed);
        }
    }

    /** 客户端：举钺格挡时身前持续环绕风息，提示当前处于反弹状态。 */
    public static void onClientPostTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) return;
        if (!player.isUsingItem() || !player.getUseItem().is(EndReverie.PARRY_HALBERD.get())) return;

        Vec3 look = player.getViewVector(1.0F);
        Vec3 front = player.getEyePosition().add(look.scale(0.9D)).add(0.0D, -0.45D, 0.0D);
        for (int i = 0; i < 3; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = 0.35D + level.getRandom().nextDouble() * 0.4D;
            level.addParticle(ParticleTypes.SMALL_GUST,
                front.x + Math.cos(angle) * radius,
                front.y + (level.getRandom().nextDouble() - 0.5D) * 0.8D,
                front.z + Math.sin(angle) * radius,
                -look.x * 0.25D, 0.15D, -look.z * 0.25D);
        }
    }
}
