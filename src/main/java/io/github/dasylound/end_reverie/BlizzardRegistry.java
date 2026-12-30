package io.github.dasylound.end_reverie;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 暴风雪登记表（按维度存盘）：记录当前生效中的暴风雪（中心、半径、结束时刻、施放者 UUID）。
 * 冰雪女皇第五式与玩家佩戴冰原皇冠召唤的暴风雪共用；每 tick 由 {@link IceCastleGuardEvents#onServerTick} 驱动：
 * 每秒对范围内所有可冻结生物施加 30 秒「寒冷」（{@link ColdEffect}），并给范围内玩家持续下发飘雪粒子。
 */
public class BlizzardRegistry extends SavedData {

    /** 暴风雪半径：100 格 */
    public static final double RADIUS = 100.0D;

    /**
     * 一场暴风雪。x/y/z 为中心，radius 为半径（球面距离），endTick 为结束的游戏时刻，
     * owner 为施放者 UUID（女皇死亡时按此清除她召唤的暴风雪；玩家施放用于记录）。
     */
    public record Blizzard(double x, double y, double z, double radius, long endTick, UUID owner) {
    }

    private static final Codec<Blizzard> BLIZZARD_CODEC = RecordCodecBuilder.create(inst -> inst.group(
        Codec.DOUBLE.fieldOf("x").forGetter(Blizzard::x),
        Codec.DOUBLE.fieldOf("y").forGetter(Blizzard::y),
        Codec.DOUBLE.fieldOf("z").forGetter(Blizzard::z),
        Codec.DOUBLE.fieldOf("radius").forGetter(Blizzard::radius),
        Codec.LONG.fieldOf("end_tick").forGetter(Blizzard::endTick),
        Codec.STRING.optionalFieldOf("owner").forGetter(b -> Optional.ofNullable(b.owner()).map(UUID::toString))
    ).apply(inst, (x, y, z, radius, endTick, owner) ->
        new Blizzard(x, y, z, radius, endTick, owner.map(UUID::fromString).orElse(null))));

    private static final Codec<BlizzardRegistry> CODEC = BLIZZARD_CODEC.listOf()
        .xmap(BlizzardRegistry::new, registry -> registry.blizzards);

    public static final SavedDataType<BlizzardRegistry> TYPE = new SavedDataType<>(
        "end_reverie_ice_blizzards", BlizzardRegistry::new, CODEC,
        DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES
    );

    private final List<Blizzard> blizzards;

    public BlizzardRegistry() {
        this(new ArrayList<>());
    }

    private BlizzardRegistry(List<Blizzard> blizzards) {
        this.blizzards = new ArrayList<>(blizzards);
    }

    public static BlizzardRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public void add(Blizzard blizzard) {
        this.blizzards.add(blizzard);
        this.setDirty();
    }

    public boolean hasOwner(UUID owner) {
        for (Blizzard b : this.blizzards) {
            if (owner.equals(b.owner())) {
                return true;
            }
        }
        return false;
    }

    public void removeOwnedBy(UUID owner) {
        if (this.blizzards.removeIf(b -> owner.equals(b.owner()))) {
            this.setDirty();
        }
    }

    /** 每 tick 驱动：过期清理、每秒施加寒冷、每 2 tick 给附近玩家下发飘雪粒子 */
    public static void tick(ServerLevel level) {
        BlizzardRegistry registry = get(level);
        long now = level.getGameTime();
        boolean changed = registry.blizzards.removeIf(b -> b.endTick() <= now);
        if (registry.blizzards.isEmpty()) {
            if (changed) {
                registry.setDirty();
            }
            return;
        }
        boolean applyCold = now % 20L == 0L;
        boolean snowing = now % 2L == 0L;
        for (Blizzard b : registry.blizzards) {
            if (applyCold) {
                double r = b.radius();
                AABB box = new AABB(b.x() - r, b.y() - r, b.z() - r, b.x() + r, b.y() + r, b.z() + r);
                List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && e.distanceToSqr(b.x(), b.y(), b.z()) <= r * r);
                for (LivingEntity entity : inside) {
                    ColdEffect.apply(entity, ColdEffect.DURATION_TICKS);
                }
            }
            if (snowing) {
                double reach = b.radius() + 16.0D;
                for (ServerPlayer player : level.players()) {
                    if (player.distanceToSqr(b.x(), b.y(), b.z()) > reach * reach) {
                        continue;
                    }
                    double px = player.getX() + (level.random.nextDouble() - 0.5D) * 18.0D;
                    double pz = player.getZ() + (level.random.nextDouble() - 0.5D) * 18.0D;
                    double py = player.getY() + 3.0D + level.random.nextDouble() * 8.0D;
                    level.sendParticles(player, ParticleTypes.SNOWFLAKE, false, false, px, py, pz,
                        4, 0.25D, 1.1D, 0.25D, 0.03D);
                    if (level.random.nextInt(3) == 0) {
                        level.sendParticles(player, ParticleTypes.WHITE_ASH, false, false, px, py, pz,
                            3, 0.4D, 0.8D, 0.4D, 0.0D);
                    }
                }
            }
        }
        if (changed) {
            registry.setDirty();
        }
    }
}
