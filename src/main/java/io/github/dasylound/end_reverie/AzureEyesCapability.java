package io.github.dasylound.end_reverie;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * 都蓝眼眸的永久增益数据：每吃一个 +2 最大生命、+1 护甲值，最多 10 个（+20 / +10）。
 * 用玩家实体 capability 存有效次数，随玩家存档序列化；死亡时经 PlayerEvent.Clone 复制，
 * 并在复活/登录时重新套用固定 ID 的永久属性 modifier（原版死亡会重建属性表）。
 */
public final class AzureEyesCapability {
    public static final int MAX_STACKS = 10;
    public static final double HEALTH_PER_STACK = 2.0;
    public static final double ARMOR_PER_STACK = 1.0;

    private static final Identifier CAP_ID = Identifier.fromNamespaceAndPath(EndReverie.MODID, "azure_eyes");
    private static final Identifier HEALTH_MODIFIER =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "azure_eyes_health");
    private static final Identifier ARMOR_MODIFIER =
        Identifier.fromNamespaceAndPath(EndReverie.MODID, "azure_eyes_armor");

    private static final CapabilityToken<Data> TOKEN = new CapabilityToken<>() {};
    public static final Capability<Data> CAP = CapabilityManager.get(TOKEN);

    private AzureEyesCapability() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.register(Data.class);
    }

    public static void onAttach(AttachCapabilitiesEvent.Entities event) {
        if (!(event.getObject() instanceof Player)) return;
        event.addCapability(CAP_ID, new Provider());
    }

    /** 死亡复活 / 跨维度传送后：复制次数并重新套用属性，保证「不随死亡消失」。 */
    public static void onClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        Player current = event.getEntity();
        original.reviveCaps();
        original.getCapability(CAP).ifPresent(old ->
            current.getCapability(CAP).ifPresent(neo -> neo.set(old.count())));
        original.invalidateCaps();
        apply(current, getCount(current));
    }

    /** 退出重进后属性表同样是新建的，登录时按存档中的次数重放。 */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        apply(event.getEntity(), getCount(event.getEntity()));
    }

    public static int getCount(Player player) {
        return player.getCapability(CAP).map(Data::count).orElse(0);
    }

    /** 有效食用一次；已达上限返回 false（调用方据此不消耗物品）。 */
    public static boolean tryConsume(Player player) {
        return player.getCapability(CAP).map(data -> {
            if (data.count() >= MAX_STACKS) return false;
            data.increment();
            apply(player, data.count());
            return true;
        }).orElse(false);
    }

    public static void apply(Player player, int count) {
        if (player.level().isClientSide()) return;
        set(player, Attributes.MAX_HEALTH, HEALTH_MODIFIER, count * HEALTH_PER_STACK);
        set(player, Attributes.ARMOR, ARMOR_MODIFIER, count * ARMOR_PER_STACK);
    }

    private static void set(Player player, Holder<Attribute> attribute, Identifier id, double value) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (value > 0) {
            instance.addPermanentModifier(new AttributeModifier(id, value, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    public static final class Data {
        private int count;

        public int count() { return count; }
        public void set(int value) { count = Math.max(0, Math.min(MAX_STACKS, value)); }
        public void increment() { set(count + 1); }

        public CompoundTag save(HolderLookup.Provider provider) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("count", count);
            return tag;
        }

        public void load(HolderLookup.Provider provider, CompoundTag tag) {
            set(tag.getIntOr("count", 0));
        }
    }

    public static final class Provider implements ICapabilitySerializable<CompoundTag> {
        private final Data data = new Data();
        private final LazyOptional<Data> optional = LazyOptional.of(() -> data);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return CAP.orEmpty(cap, optional);
        }

        @Override
        public CompoundTag serializeNBT(HolderLookup.Provider provider) {
            return data.save(provider);
        }

        @Override
        public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
            data.load(provider, tag);
        }
    }
}
