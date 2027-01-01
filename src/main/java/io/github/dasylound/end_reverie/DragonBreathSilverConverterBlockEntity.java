package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 龙息银质信号源转换器方块实体：
 * - 银质能量储存在本机（上限 {@link #MAX_SILVER_ENERGY}），单位换算为「银发电机可输出的 tick 数」；
 * - 每次龙息（末影龙喷息 / 孪生恐惧龙息弹生成的龙息云，DRAGON_BREATH 粒子的 AreaEffectCloud）
 *   覆盖到机器时一次性注入 {@link #BREATH_HIT_SILVER_ENERGY}（等同 1 瓶龙息），同一朵云只结算一次；
 * - 左侧能源槽（槽位 0）只收龙息瓶，整瓶消耗并注入 {@link #BOTTLE_SILVER_ENERGY} 点；
 * - 贴着放置的银发电机通过 {@link #extractSilverEnergy(int)} 抽取银质能量续接信号倒计时。
 */
public class DragonBreathSilverConverterBlockEntity extends BlockEntity implements MenuProvider, Container {
    public static final int SIZE = 1;
    public static final int SILVER_SLOT = 0;
    /** 银质能量上限：可支持银发电机连续输出 24000 tick（20 分钟）信号，即 10 瓶龙息。 */
    public static final int MAX_SILVER_ENERGY = 24000;
    /** 1 瓶龙息注入的银质能量：与银发电机里煤的燃烧时长一致（1600 × 1.5 = 2400 tick）。 */
    public static final int BOTTLE_SILVER_ENERGY = 2400;
    /** 一次龙息（一朵新的龙息云覆盖机器）注入的银质能量：对标一瓶龙息瓶，即 {@link #BOTTLE_SILVER_ENERGY}。 */
    public static final int BREATH_HIT_SILVER_ENERGY = BOTTLE_SILVER_ENERGY;

    /** 已结算过的龙息云 UUID：同一朵云持续覆盖时不会重复给能量。 */
    private final Set<UUID> awardedClouds = new HashSet<>();

    private static final String NBT_ENERGY = "SilverEnergy";
    private static final String NBT_AWARDED_CLOUDS = "AwardedBreathClouds";

    private final ItemStack[] items = new ItemStack[SIZE];
    private int silverEnergy = 0;
    private boolean breathing = false;

    /** 向 GUI 同步的数据：0 = 当前银质能量，1 = 上限，2 = 是否正被龙息覆盖 */
    public final ContainerData dataAccess = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> silverEnergy;
                case 1 -> MAX_SILVER_ENERGY;
                case 2 -> breathing ? 1 : 0;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            switch (index) {
                case 0 -> silverEnergy = value;
                case 2 -> breathing = value != 0;
                default -> { }
            }
        }
        @Override public int getCount() {
            return 3;
        }
    };

    public DragonBreathSilverConverterBlockEntity(BlockPos pos, BlockState state) {
        super(EndReverie.DRAGON_BREATH_SILVER_CONVERTER_BE.get(), pos, state);
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
    }

    public int getSilverEnergy() {
        return silverEnergy;
    }

    public boolean isBreathing() {
        return breathing;
    }

    /**
     * 供银发电机抽取银质能量：最多抽 {@code maxAmount}，返回实际抽到的数量（0 表示已耗尽）。
     */
    public int extractSilverEnergy(int maxAmount) {
        if (silverEnergy <= 0 || maxAmount <= 0) return 0;
        int taken = Math.min(maxAmount, silverEnergy);
        silverEnergy -= taken;
        setChanged();
        return taken;
    }

    /** 检查机器位置是否被龙息云覆盖（与末影守卫判定龙息的规则一致）。 */
    public static boolean isCoveredByDragonBreath(ServerLevel level, BlockPos pos) {
        return !coveringDragonBreathClouds(level, pos).isEmpty();
    }

    /** 当前覆盖机器位置的全部龙息云（粒子为 DRAGON_BREATH 的 AreaEffectCloud）。 */
    public static List<AreaEffectCloud> coveringDragonBreathClouds(ServerLevel level, BlockPos pos) {
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        AABB box = new AABB(pos).inflate(8.0D);
        List<AreaEffectCloud> result = new ArrayList<>();
        for (AreaEffectCloud cloud : level.getEntitiesOfClass(AreaEffectCloud.class, box)) {
            if (!(cloud.getParticle() instanceof PowerParticleOption option)
                || option.getType() != ParticleTypes.DRAGON_BREATH) continue;
            float radius = cloud.getRadius();
            if (radius <= 0.0F) continue;
            double dx = cx - cloud.getX();
            double dz = cz - cloud.getZ();
            if (dx * dx + dz * dz <= (double) radius * radius
                && Math.abs(cy - cloud.getY()) <= (double) radius + 2.0D) {
                result.add(cloud);
            }
        }
        return result;
    }

    public static void tick(ServerLevel level, BlockPos pos, BlockState state,
                            DragonBreathSilverConverterBlockEntity be) {
        boolean changed = false;

        // 1. 龙息云覆盖：每朵新出现的龙息云结算一次「一次龙息」的能量，等同 1 瓶龙息
        List<AreaEffectCloud> clouds = coveringDragonBreathClouds(level, pos);
        boolean covered = !clouds.isEmpty();
        if (covered != be.breathing) {
            be.breathing = covered;
            changed = true;
        }
        for (AreaEffectCloud cloud : clouds) {
            if (!be.awardedClouds.add(cloud.getUUID())) continue; // 同一朵云只结算一次
            be.silverEnergy = Math.min(MAX_SILVER_ENERGY, be.silverEnergy + BREATH_HIT_SILVER_ENERGY);
            changed = true;
            level.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.6F, 1.4F);
            level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                10, 0.3D, 0.15D, 0.3D, 0.02D);
        }
        // 云散去后从已结算集合中移除，避免集合无限增长；残留 UUID 不会影响新云（UUID 唯一）
        if (!be.awardedClouds.isEmpty()) {
            Set<UUID> alive = new HashSet<>();
            for (AreaEffectCloud cloud : clouds) alive.add(cloud.getUUID());
            if (be.awardedClouds.retainAll(alive)) changed = true;
        }
        if (covered && level.getGameTime() % 4L == 0L) {
            // 机器顶部飘出龙息微粒，提示正被龙息覆盖
            level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                2, 0.25D, 0.1D, 0.25D, 0.01D);
        }

        // 2. 左侧能源槽：龙息瓶整瓶转化为银质能量（放满不够空间时暂不消耗，避免浪费）
        ItemStack bottle = be.items[SILVER_SLOT];
        if (bottle.is(Items.DRAGON_BREATH)
                && be.silverEnergy <= MAX_SILVER_ENERGY - BOTTLE_SILVER_ENERGY) {
            bottle.shrink(1);
            if (bottle.isEmpty()) be.items[SILVER_SLOT] = ItemStack.EMPTY;
            be.silverEnergy = Math.min(MAX_SILVER_ENERGY, be.silverEnergy + BOTTLE_SILVER_ENERGY);
            changed = true;
            level.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.6F, 1.4F);
            level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                10, 0.3D, 0.15D, 0.3D, 0.02D);
        }

        if (changed) be.setChanged();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.end_reverie.dragon_breath_silver_converter");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new DragonBreathSilverConverterMenu(containerId, inventory, this, dataAccess);
    }

    @Override public int getContainerSize() { return SIZE; }

    @Override public boolean isEmpty() {
        for (ItemStack s : items) if (!s.isEmpty()) return false;
        return true;
    }

    @Override public ItemStack getItem(int slot) {
        return slot >= 0 && slot < SIZE ? items[slot] : ItemStack.EMPTY;
    }

    @Override public ItemStack removeItem(int slot, int count) {
        if (slot < 0 || slot >= SIZE) return ItemStack.EMPTY;
        ItemStack s = items[slot];
        if (s.isEmpty()) return ItemStack.EMPTY;
        int n = Math.min(count, s.getCount());
        ItemStack out = s.split(n);
        if (s.isEmpty()) items[slot] = ItemStack.EMPTY;
        setChanged();
        return out;
    }

    @Override public ItemStack removeItemNoUpdate(int slot) {
        if (slot < 0 || slot >= SIZE) return ItemStack.EMPTY;
        ItemStack s = items[slot];
        items[slot] = ItemStack.EMPTY;
        return s;
    }

    @Override public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SIZE) return;
        items[slot] = stack;
        setChanged();
    }

    @Override public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override public void clearContent() {
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
        setChanged();
    }

    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt(NBT_ENERGY, silverEnergy);
        var cloudList = output.childrenList(NBT_AWARDED_CLOUDS);
        for (UUID id : awardedClouds) {
            var child = cloudList.addChild();
            child.putString("Id", id.toString());
        }
        var list = output.childrenList("Items");
        for (int i = 0; i < SIZE; i++) {
            if (!items[i].isEmpty()) {
                var child = list.addChild();
                child.putInt("Slot", i);
                child.store("item", ItemStack.CODEC, items[i]);
            }
        }
    }

    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < SIZE; i++) items[i] = ItemStack.EMPTY;
        silverEnergy = input.getIntOr(NBT_ENERGY, 0);
        awardedClouds.clear();
        for (ValueInput child : input.childrenListOrEmpty(NBT_AWARDED_CLOUDS)) {
            String raw = child.getStringOr("Id", "");
            try {
                if (!raw.isEmpty()) awardedClouds.add(UUID.fromString(raw));
            } catch (IllegalArgumentException ignored) { }
        }
        for (ValueInput child : input.childrenListOrEmpty("Items")) {
            int slot = child.getIntOr("Slot", -1);
            if (slot >= 0 && slot < SIZE) {
                items[slot] = child.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            }
        }
    }
}
