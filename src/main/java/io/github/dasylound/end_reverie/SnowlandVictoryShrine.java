package io.github.dasylound.end_reverie;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * 插在冰原最高方块上的雪国胜利之剑（神龛）：
 * 只有同时满足以下条件的玩家才能右键拔起并拾取：
 * <ol>
 *   <li>身上带有「村庄英雄」效果；</li>
 *   <li>从未主动激怒过冰雪女皇（破坏性攻击一次即永久记录）；</li>
 *   <li>已亲手击杀该冰原（以剑所在位置为中心、半径 96 格，与绝望冰雕自然生成分区一致）内的全部绝望冰雕，
 *       即范围内已无存活的绝望冰雕，且该玩家在此范围内有过击杀记录。</li>
 * </ol>
 */
public final class SnowlandVictoryShrine {

    /** 「该冰原」的范围半径：与绝望冰雕自然生成的分区半径保持一致（96 格）。 */
    public static final double WILDS_RADIUS = DespairIceSculptureEntity.WILDS_RADIUS;

    private static final DustParticleOptions PICKUP_DUST = new DustParticleOptions(0xBFEFFF, 1.4F);
    private static final DustParticleOptions PICKUP_PALE = new DustParticleOptions(0xFFFFFF, 1.1F);

    private SnowlandVictoryShrine() {
    }

    /** 神龛右键：服务端校验所有拔剑条件，成功则移除神龛并把雪国胜利之剑交给玩家。 */
    public static void tryPickup(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!player.hasEffect(MobEffects.HERO_OF_THE_VILLAGE)) {
            player.displayClientMessage(Component.translatable("message.end_reverie.victory_shrine.need_hero")
                .withStyle(ChatFormatting.GOLD), true);
            return;
        }
        SnowlandVictoryShrineData data = SnowlandVictoryShrineData.get(level);
        if (data.hasAngeredQueen(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.end_reverie.victory_shrine.angered_queen")
                .withStyle(ChatFormatting.RED), true);
            return;
        }
        int remaining = countLivingSculptures(level, pos);
        if (remaining > 0) {
            player.displayClientMessage(Component.translatable(
                    "message.end_reverie.victory_shrine.sculptures_remain", remaining)
                .withStyle(ChatFormatting.AQUA), true);
            return;
        }
        if (!data.hasSculptureKillNear(player.getUUID(), pos, WILDS_RADIUS)) {
            player.displayClientMessage(Component.translatable("message.end_reverie.victory_shrine.need_sculpture_kill")
                .withStyle(ChatFormatting.AQUA), true);
            return;
        }

        // 拔剑成功：移除插在地上的剑，把武器交给玩家（背包满则掉落在脚边）
        level.removeBlock(pos, false);
        ItemStack sword = new ItemStack(EndReverie.SNOWLAND_VICTORY_SWORD.get());
        if (!player.getInventory().add(sword)) {
            player.drop(sword, false);
        }
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.8D;
        double z = pos.getZ() + 0.5D;
        level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 48, 0.5D, 0.8D, 0.5D, 0.06D);
        level.sendParticles(PICKUP_DUST, x, y, z, 36, 0.4D, 0.9D, 0.4D, 0.12D);
        level.sendParticles(PICKUP_PALE, x, y, z, 18, 0.3D, 0.8D, 0.3D, 0.08D);
        level.playSound(null, x, y, z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.2F);
        level.playSound(null, x, y, z, SoundEvents.TRIDENT_RETURN, SoundSource.BLOCKS, 1.0F, 0.8F);
        player.displayClientMessage(Component.translatable("message.end_reverie.victory_shrine.picked")
            .withStyle(ChatFormatting.GOLD), true);
    }

    /** 统计以神龛为中心、半径 96 格（水平距离）内仍存活的绝望冰雕数量。 */
    private static int countLivingSculptures(ServerLevel level, BlockPos pos) {
        double r2 = WILDS_RADIUS * WILDS_RADIUS;
        double cx = pos.getX() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        AABB area = new AABB(pos).inflate(WILDS_RADIUS);
        int alive = 0;
        for (DespairIceSculptureEntity sculpture : level.getEntitiesOfClass(
            DespairIceSculptureEntity.class, area, Entity::isAlive)) {
            double dx = sculpture.getX() - cx;
            double dz = sculpture.getZ() - cz;
            if (dx * dx + dz * dz <= r2) {
                alive++;
            }
        }
        return alive;
    }

    /** 玩家击杀绝望冰雕时记录击杀位置（弓箭等玩家弹射物击杀也计入，伤害来源的实体仍是玩家）。 */
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof DespairIceSculptureEntity sculpture)) {
            return;
        }
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        SnowlandVictoryShrineData.get(level).recordSculptureKill(player.getUUID(), sculpture.blockPosition());
    }
}
