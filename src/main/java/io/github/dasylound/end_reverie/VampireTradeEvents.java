package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.UUID;

/**
 * 银十字架契约交易：
 * - 手持银十字架右键未绑定的高级吸血鬼，可用 1 个复活图腾或一半生命上限买断敌对状态；
 *   一只高级吸血鬼只与一名玩家交易，一名玩家可契约多只。
 * - 契约后该吸血鬼成为友方单位，玩家攻击某敌人时会同步标记给所有契约吸血鬼（及其召唤物）追击。
 * - 契约吸血鬼可通过右键银十字架主动吸取契约玩家生命、或濒危时自动吸取 1 点生命回血，
 *   也可以接受治疗药水（右键或喷溅）回复生命。
 */
public final class VampireTradeEvents {

    private static final float ACTIVE_DRAIN_HP = 2.0F;
    private static final float MIN_HEALTH_COST_RESULT = 2.0F;

    /** 右键实体：银十字架交易 / 友方输血 / 治疗药水治疗；返回 true 表示已处理并取消原交互 */
    public static boolean onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AdvancedVampireEntity vampire)) return false;
        Player player = event.getEntity();
        if (player.level().isClientSide()) return false;

        ItemStack held = player.getItemInHand(event.getHand());
        boolean cross = held.is(EndReverie.SILVER_CROSS.get());
        boolean healingPotion = !held.isEmpty() && getInstantHealAmount(held) > 0.0F;
        if (!cross && !healingPotion) return false;

        if (vampire.isBoundTo(player)) {
            if (cross) {
                if (vampire.getHealth() >= vampire.getMaxHealth()) {
                    player.displayClientMessage(Component.translatable("chat.end_reverie.vampire_bargain_full"), true);
                    return true;
                }
                float healed = vampire.drainHealthFromPlayer(player, ACTIVE_DRAIN_HP);
                if (healed > 0.0F) {
                    player.displayClientMessage(
                        Component.translatable("chat.end_reverie.vampire_bargain_drain", format(healed)), true);
                } else {
                    player.displayClientMessage(
                        Component.translatable("chat.end_reverie.vampire_bargain_cost"), true);
                }
            } else if (healingPotion) {
                float amount = getInstantHealAmount(held);
                if (vampire.getHealth() >= vampire.getMaxHealth()) {
                    player.displayClientMessage(Component.translatable("chat.end_reverie.vampire_bargain_full"), true);
                    return true;
                }
                float healed = vampire.healFromPotion(amount);
                if (healed > 0.0F) {
                    if (!player.isCreative()) held.shrink(1);
                    player.displayClientMessage(
                        Component.translatable("chat.end_reverie.vampire_bargain_potion", format(healed)), true);
                }
            }
            return true;
        }

        if (vampire.isAllied()) {
            player.displayClientMessage(
                Component.translatable("chat.end_reverie.vampire_bargain_wrong_owner"), false);
            return true;
        }
        if (cross) {
            attemptTrade(vampire, player);
            return true;
        }
        return false;
    }

    /** 执行交易：优先复活图腾；潜行时优先献出一半生命上限；否则无图腾则扣一半上限 */
    private static void attemptTrade(AdvancedVampireEntity vampire, Player player) {
        AttributeInstance maxHealthAttr = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealthAttr == null) return;
        double currentMax = maxHealthAttr.getValue();
        double cost = currentMax * 0.5D;
        boolean canPayHealth = currentMax - cost >= MIN_HEALTH_COST_RESULT;

        boolean paidWithTotem = false;
        if (!player.isShiftKeyDown() || !canPayHealth) {
            paidWithTotem = consumeTotem(player);
        }

        if (paidWithTotem) {
            vampire.bindToPlayer(player);
            player.displayClientMessage(
                Component.translatable("chat.end_reverie.vampire_bargain_totem"), false);
            return;
        }

        if (!canPayHealth) {
            player.displayClientMessage(
                Component.translatable("chat.end_reverie.vampire_bargain_cost"), false);
            return;
        }

        Identifier modifierId = EndReverie.id("vampire_bargain_" + UUID.randomUUID().toString().substring(0, 8));
        maxHealthAttr.addPermanentModifier(
            new AttributeModifier(modifierId, -cost, AttributeModifier.Operation.ADD_VALUE));
        player.setHealth(Math.min(player.getHealth(), (float) maxHealthAttr.getValue()));
        vampire.bindToPlayer(player);
        player.displayClientMessage(
            Component.translatable("chat.end_reverie.vampire_bargain_health", format((float) cost)), false);
    }

    /** 从背包或副手消耗 1 个复活图腾 */
    private static boolean consumeTotem(Player player) {
        ItemStack offhand = player.getOffhandItem();
        if (offhand.is(Items.TOTEM_OF_UNDYING)) {
            offhand.shrink(1);
            return true;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(Items.TOTEM_OF_UNDYING)) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    /** 读取药水（瓶装/喷溅/滞留）的瞬间治疗量 */
    private static float getInstantHealAmount(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return 0.0F;
        float heal = 0.0F;
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (effect.getEffect().is(MobEffects.INSTANT_HEALTH)) {
                heal += 4.0F * (1 << Math.min(effect.getAmplifier(), 4));
            }
        }
        return heal;
    }

    /** 玩家造成伤害时，通知所有契约吸血鬼（及其召唤物）把该目标标记为敌人 */
    public static void onLivingHurt(LivingHurtEvent event) {
        Entity attacker = event.getSource().getEntity();
        LivingEntity victim = event.getEntity();
        if (!(attacker instanceof Player player) || victim == player || victim.level().isClientSide()) return;
        if (victim instanceof AdvancedVampireEntity av && av.isBoundTo(player)) return;
        if (victim instanceof LowerVampireEntity minion && minion.isBoundPlayer(player)) return;
        if (victim instanceof BloodthirstyBatEntity bat && bat.isBoundPlayer(player)) return;

        AABB box = new AABB(player.getX() - 64.0D, player.getY() - 64.0D, player.getZ() - 64.0D,
            player.getX() + 64.0D, player.getY() + 64.0D, player.getZ() + 64.0D);
        for (AdvancedVampireEntity ally : player.level().getEntitiesOfClass(AdvancedVampireEntity.class, box)) {
            if (ally.isBoundTo(player)) ally.markEnemy(victim);
        }
        for (LowerVampireEntity minion : player.level().getEntitiesOfClass(LowerVampireEntity.class, box)) {
            if (minion.isBoundPlayer(player) && !minion.isBoundPlayer(victim)) minion.setTarget(victim);
        }
        for (BloodthirstyBatEntity bat : player.level().getEntitiesOfClass(BloodthirstyBatEntity.class, box)) {
            if (bat.isBoundPlayer(player) && !bat.isBoundPlayer(victim)) bat.setTarget(victim);
        }
    }

    /** 契约者受到生物伤害：其所有契约高级吸血鬼及友方召唤物立刻反击伤害者 */
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) return;
        Entity attacker = event.getSource().getEntity();
        if (!(attacker instanceof LivingEntity enemy) || enemy == player || !enemy.isAlive()) return;

        MinecraftServer server = player.level().getServer();
        if (server == null) return;
        for (ServerLevel level : server.getAllLevels()) {
            for (AdvancedVampireEntity ally : level.getEntitiesOfClass(
                AdvancedVampireEntity.class, VampireAllegiance.WORLD_BOX)) {
                if (ally.isBoundTo(player) && !ally.isBoundPlayer(enemy)) {
                    ally.markEnemy(enemy);
                }
            }
            for (LowerVampireEntity minion : level.getEntitiesOfClass(
                LowerVampireEntity.class, VampireAllegiance.WORLD_BOX)) {
                if (minion.isBoundPlayer(player) && !minion.isBoundPlayer(enemy)) {
                    minion.setTarget(enemy);
                }
            }
            for (BloodthirstyBatEntity bat : level.getEntitiesOfClass(
                BloodthirstyBatEntity.class, VampireAllegiance.WORLD_BOX)) {
                if (bat.isBoundPlayer(player) && !bat.isBoundPlayer(enemy)) {
                    bat.setTarget(enemy);
                }
            }
        }
    }

    /** 契约者死亡：其契约的所有高级吸血鬼回归野生，友方召唤物一并解绑；复活后需重新交易 */
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) return;
        VampireAllegiance.incrementContractGeneration(player);
        UUID uuid = player.getUUID();
        MinecraftServer server = player.level().getServer();
        for (ServerLevel level : server.getAllLevels()) {
            for (AdvancedVampireEntity vampire : level.getEntitiesOfClass(
                AdvancedVampireEntity.class, VampireAllegiance.WORLD_BOX)) {
                if (vampire.isBoundTo(player)) vampire.unbindPlayer();
            }
            VampireAllegiance.releaseMinions(level, uuid);
        }
    }

    private static String format(float value) {
        return value % 1.0F == 0.0F ? String.valueOf((int) value) : String.format("%.1f", value);
    }

    private VampireTradeEvents() {}
}
