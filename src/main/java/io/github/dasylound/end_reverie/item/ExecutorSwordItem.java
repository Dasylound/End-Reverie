package io.github.dasylound.end_reverie.item;

import io.github.dasylound.end_reverie.EndReverie;
import io.github.dasylound.end_reverie.ExecutorSwordProjectile;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

import java.util.List;
import java.util.function.Consumer;

/**
 * 代行者之剑：可叠加 3 把的飞剑。
 * <ul>
 *   <li>近战基础伤害 9；攻速随手中叠放数量变化：1 把 0.6、2 把 0.7、3 把 0.8；耐久 227；</li>
 *   <li>投掷仿照三叉戟：右键按住蓄势（三叉戟旋转动作），松手投出飞剑；</li>
 *   <li>蓄力期间显示马匹跳跃条式的三段蓄力条，蓄力值在 0→满→0 之间往返摆动，
 *       按手中叠放数量均分为若干段，松手时所在段决定一次投出几把（1~3 把，不超过手中数量）；</li>
 *   <li>飞剑受重力飞行，命中生物造成 9 点伤害，落地后插在原地，走上去即可拾回；</li>
 *   <li>攻速加成由玩家 tick 时的临时属性修饰器提供，不写入物品组件，保证拾回后同耐久同组件能正常合并回 3 把。</li>
 * </ul>
 */
public class ExecutorSwordItem extends Item {

    public static final int MAX_STACK = 3;
    public static final int DURABILITY = 227;
    /** 蓄力条单向摆满所需 tick（0.75 秒单程，往返 1.5 秒一圈）。 */
    public static final int CHARGE_UP_TICKS = 15;
    /** 蓄力条往返一圈的 tick 数。 */
    public static final int CHARGE_CYCLE_TICKS = CHARGE_UP_TICKS * 2;
    /** 飞剑出手速度（与三叉戟一致）。 */
    public static final float THROW_SPEED = 2.5F;

    /** 近战 +8 点（玩家基础 1 点，合计 9 点）。 */
    private static final double ATTACK_DAMAGE_MODIFIER = 8.0D;
    /** 基础攻速 0.6（玩家 4.0 - 3.4）；2 把 / 3 把时再各 +0.1。 */
    private static final double BASE_SPEED_MODIFIER = -3.4D;
    private static final double STACK_SPEED_BONUS = 0.1D;
    private static final Identifier STACK_SPEED_ID =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "executor_sword_stack_speed");

    public ExecutorSwordItem(Properties properties) {
        super(buildSwordProperties(properties));
    }

    /**
     * 手动拼装原版剑的组件，但故意不写入 DAMAGE 组件：
     * 1.21.11 的 Item.Properties.durability()/sword() 会同时写入 MAX_DAMAGE、DAMAGE=0 并把
     * 最大堆叠重置为 1；物品构造校验又禁止「同时有 DAMAGE 组件且可堆叠」。
     * 这里只写 MAX_DAMAGE=227 与 MAX_STACK_SIZE=3，不写 DAMAGE；
     * 耐久判定由 ExecutorSwordDurabilityMixin 放开（见该类注释），
     * 首次消耗耐久时原版 hurtAndBreak 会自行把 DAMAGE 写进该把剑的组件里。
     */
    private static Properties buildSwordProperties(Properties properties) {
        HolderGetter<Block> blocks = BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.BLOCK);
        Tool swordTool = new Tool(
            List.of(
                Tool.Rule.minesAndDrops(HolderSet.direct(Blocks.COBWEB.builtInRegistryHolder()), 15.0F),
                Tool.Rule.overrideSpeed(blocks.getOrThrow(BlockTags.SWORD_INSTANTLY_MINES), Float.MAX_VALUE),
                Tool.Rule.overrideSpeed(blocks.getOrThrow(BlockTags.SWORD_EFFICIENT), 1.5F)),
            1.0F, 2, false);
        ItemAttributeModifiers attributes = ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_ID, ATTACK_DAMAGE_MODIFIER, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_ID, BASE_SPEED_MODIFIER, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND)
            .build();
        return properties
            .component(DataComponents.MAX_DAMAGE, DURABILITY)
            .repairable(ToolMaterial.DIAMOND.repairItems())
            .enchantable(ToolMaterial.DIAMOND.enchantmentValue())
            .component(DataComponents.TOOL, swordTool)
            .attributes(attributes)
            .component(DataComponents.WEAPON, new Weapon(1))
            .stacksTo(MAX_STACK);
    }

    /** 主手叠放数量对应的攻速额外加成：1 把 0、2 把 +0.1、3 把 +0.2。 */
    public static double stackSpeedBonus(int count) {
        return STACK_SPEED_BONUS * (Mth.clamp(count, 1, MAX_STACK) - 1);
    }

    /**
     * 每 tick 根据主手是否为代行者之剑及其叠放数量，维护攻击速度的临时修饰器。
     * 这样物品本身的 ATTRIBUTE_MODIFIERS 组件恒定不变，丢出后拾回的剑可以和背包里的剑正常合并。
     */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (player.level().isClientSide()) return;
        AttributeInstance attackSpeed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attackSpeed == null) return;
        ItemStack mainHand = player.getMainHandItem();
        double bonus = mainHand.getItem() instanceof ExecutorSwordItem
            ? stackSpeedBonus(mainHand.getCount())
            : 0.0D;
        if (bonus <= 0.0D) {
            if (attackSpeed.hasModifier(STACK_SPEED_ID)) {
                attackSpeed.removeModifier(STACK_SPEED_ID);
            }
        } else {
            attackSpeed.addOrUpdateTransientModifier(new AttributeModifier(
                STACK_SPEED_ID, bonus, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** 蓄力条进度 0..1：像马匹跳跃条一样在 0→满→0 之间来回摆动。 */
    public static float chargeAt(int elapsedTicks) {
        int p = Math.floorMod(elapsedTicks, CHARGE_CYCLE_TICKS);
        int t = p <= CHARGE_UP_TICKS ? p : CHARGE_CYCLE_TICKS - p;
        return Mth.clamp(t / (float) CHARGE_UP_TICKS, 0.0F, 1.0F);
    }

    /** 根据蓄力进度与手中数量（1~3）求出这一次松手会投出几把。 */
    public static int selectedCount(float charge, int available) {
        int avail = Mth.clamp(available, 0, MAX_STACK);
        if (avail <= 0) return 0;
        int n = 1 + (int) (charge * avail);
        return Mth.clamp(n, 1, avail);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity entity) {
        return 72000;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.TRIDENT;
    }

    /**
     * 松手：按蓄力条所在段决定投出 1~3 把（不超过手中数量）。
     * 仿三叉戟：每把都是带当前耐久与组件分出的飞剑，创造模式不扣物品；
     * 飞剑落地后插在原地可拾回，拾回的剑自动并回背包里的同组件剑堆。
     */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, net.minecraft.world.entity.LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return false;
        if (!(level instanceof ServerLevel serverLevel)) return true;
        int available = Mth.clamp(stack.getCount(), 0, MAX_STACK);
        if (available <= 0) return false;
        int elapsed = Math.max(0, getUseDuration(stack, entity) - timeLeft);
        int count = selectedCount(chargeAt(elapsed), available);
        if (count <= 0) return false;

        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 right = new Vec3(-look.z, 0.0D, look.x);
        right = right.lengthSqr() > 1.0E-6D ? right.normalize() : new Vec3(1.0D, 0.0D, 0.0D);
        Vec3 eye = player.getEyePosition(1.0F);
        AbstractArrow.Pickup pickup = player.hasInfiniteMaterials()
            ? AbstractArrow.Pickup.CREATIVE_ONLY
            : AbstractArrow.Pickup.ALLOWED;
        for (int i = 0; i < count && !stack.isEmpty(); i++) {
            // 与三叉戟一致：分出一把（含耐久等组件）掷出；创造模式不减少原堆叠
            ItemStack thrown = stack.consumeAndReturn(1, player);
            double offset = (i - (count - 1) / 2.0D) * 0.32D;
            Vec3 start = eye.add(look.scale(0.55D)).add(right.scale(offset)).add(0.0D, -0.12D, 0.0D);
            ExecutorSwordProjectile projectile = new ExecutorSwordProjectile(
                EndReverie.EXECUTOR_SWORD_PROJECTILE.get(), player, serverLevel, thrown);
            projectile.setPos(start.x, start.y, start.z);
            projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, THROW_SPEED, 0.0F);
            projectile.setPickupMode(pickup);
            serverLevel.addFreshEntity(projectile);
        }
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.end_reverie.executor_sword.1")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.executor_sword.2")
            .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.end_reverie.executor_sword.3")
            .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, tooltip, flag);
    }
}
