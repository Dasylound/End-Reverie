package io.github.dasylound.end_reverie;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 银粉临时附魔：副手持 ≥16 个银粉、主手持原版工具或盔甲时右键，
 * 消耗副手 16 个银粉，给主手物品附上 30 秒银特质（{@link SilverTrait}）。
 *
 * 可附魔范围：原版（minecraft 命名空间）工具 + 盔甲。
 * 本模组自带的银工具/银甲不在范围内（它们天生带银效果，无需附魔）。
 */
public final class SilverPowderEnchantEvent {

    /** 附魔一次需要的银粉数量（一组 = 16） */
    private static final int REQUIRED_POWDER = 16;

    /**
     * 右键使用物品事件。返回 true 表示取消本次右键，
     * 避免主手工具自身的 use 行为（如弓拉弦）与副手银粉被放置。
     */
    public static boolean onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        // 附魔走主手右键；副手右键（左手）不触发，避免一次右键重复处理
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return false;
        }

        Player player = event.getEntity();
        Level level = player.level();
        ItemStack offhand = player.getOffhandItem();
        ItemStack mainhand = player.getMainHandItem();

        // 副手必须是银粉且数量足够一组
        if (!offhand.is(EndReverie.SILVER_POWDER.get()) || offhand.getCount() < REQUIRED_POWDER) {
            return false;
        }
        // 主手必须是可附魔的原版工具/盔甲
        if (!isEnchantableToolOrArmor(mainhand)) {
            return false;
        }

        // 服务端执行实际消耗与附魔（客户端只取消事件，避免不同步）
        if (!level.isClientSide()) {
            if (!player.isCreative()) {
                offhand.shrink(REQUIRED_POWDER);
            }
            SilverTrait.apply(mainhand, level);
            level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        }

        return true;
    }

    /** 主手物品是否为可附魔的原版工具或盔甲 */
    private static boolean isEnchantableToolOrArmor(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // 只认原版命名空间：本模组银工具/银甲、其他模组物品均不在范围内
        Identifier id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || !"minecraft".equals(id.getNamespace())) {
            return false;
        }
        // 盔甲：带 EQUIPPABLE 组件且槽位是护甲（头/胸/腿/靴）
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable != null && equippable.slot().isArmor()) {
            return true;
        }
        // 工具：带 TOOL 组件（剑/镐/斧/铲/锄/剪刀等）或命中已知工具标签
        if (stack.has(DataComponents.TOOL)) {
            return true;
        }
        if (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES)
            || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES) || stack.is(ItemTags.SPEARS)) {
            return true;
        }
        // 弓 / 弩 / 三叉戟（无 TOOL 组件，用可附魔标签判断）
        if (stack.is(ItemTags.BOW_ENCHANTABLE) || stack.is(ItemTags.CROSSBOW_ENCHANTABLE)
            || stack.is(ItemTags.TRIDENT_ENCHANTABLE)) {
            return true;
        }
        return false;
    }

    private SilverPowderEnchantEvent() {}
}
