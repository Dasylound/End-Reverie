package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.living.MobSpawnEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 狼人自然分布控制（仅作用于 NATURAL 自然刷新，不影响刷怪蛋/指令/召唤）：
 * - 仍只在该隐墓地群系刷新（add_werewolf_spawn.json），每组 4~6 只；
 * - 距任意已登记该隐族城堡中心至少 112 格（城堡约 72×134，相当于城墙外 40 格以上）；
 * - 同组狼人彼此水平间距至少 10 格：过近时向外寻找合法落点散开，找不到则放弃该只；
 * - 不同狼人组中心水平间距至少 56 格，避免多组在同一片区域叠刷。
 */
public final class WerewolfPopulation {

    /** 距任意该隐族城堡中心的最小水平距离 */
    public static final int CASTLE_MIN_DISTANCE = 112;
    /** 组内 / 个体之间的最小水平间距 */
    public static final int PACK_MIN_SPACING = 10;
    /** 不同狼人组中心之间的最小水平间距 */
    public static final int GROUP_MIN_SPACING = 56;
    /** 与某个活跃组中心在此半径内视为同组后续成员 */
    private static final int SAME_GROUP_RADIUS = 32;
    /** 打散落点时的最大搜索半径 */
    private static final int RELOCATE_MAX_RADIUS = 28;
    private static final int RELOCATE_MIN_RADIUS = 4;
    private static final int MAX_RELOCATE_TRIES = 64;
    /** 活跃组记录的保留时间（tick），足够覆盖一整组 4~6 只的同批生成 */
    private static final long GROUP_TTL_TICKS = 300L;

    private static final List<GroupRecord> GROUPS = new ArrayList<>();

    private WerewolfPopulation() {}

    private static final class GroupRecord {
        final ResourceKey<Level> dimension;
        double x;
        double z;
        long lastTick;

        GroupRecord(ResourceKey<Level> dimension, double x, double z, long tick) {
            this.dimension = dimension;
            this.x = x;
            this.z = z;
            this.lastTick = tick;
        }
    }

    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        var mob = event.getEntity();
        if (mob.getType() != EndReverie.WEREWOLF.get()) return;
        if (event.getSpawnReason() != EntitySpawnReason.NATURAL) return;
        if (!(mob.level() instanceof ServerLevel level)) return;

        BlockPos original = mob.blockPosition();
        if (CainCastleRegistry.distanceToNearestCastle(level, original.getX(), original.getZ()) < CASTLE_MIN_DISTANCE) {
            event.setSpawnCancelled(true);
            return;
        }

        long now = level.getGameTime();
        GROUPS.removeIf(g -> now - g.lastTick > GROUP_TTL_TICKS);

        double originX = original.getX() + 0.5D;
        double originZ = original.getZ() + 0.5D;
        GroupRecord group = null;
        double nearestGroupDist = Double.MAX_VALUE;
        for (GroupRecord g : GROUPS) {
            if (!g.dimension.equals(level.dimension())) continue;
            double d = horizontalDistance(originX, originZ, g.x, g.z);
            if (d < nearestGroupDist) {
                nearestGroupDist = d;
                group = g;
            }
        }

        if (nearestGroupDist > SAME_GROUP_RADIUS) {
            // 新组：与所有活跃组中心至少隔 GROUP_MIN_SPACING，避免两组刷得太近
            for (GroupRecord g : GROUPS) {
                if (!g.dimension.equals(level.dimension())) continue;
                if (horizontalDistance(originX, originZ, g.x, g.z) < GROUP_MIN_SPACING) {
                    event.setSpawnCancelled(true);
                    return;
                }
            }
            group = new GroupRecord(level.dimension(), originX, originZ, now);
            GROUPS.add(group);
        } else {
            group.lastTick = now;
        }

        BlockPos target = original;
        if (tooCloseToWerewolf(level, originX, originZ)) {
            target = findSpacedPosition(level, original);
            if (target == null) {
                event.setSpawnCancelled(true);
                return;
            }
            mob.setPos(target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D);
        }

        group.x = (group.x + target.getX() + 0.5D) * 0.5D;
        group.z = (group.z + target.getZ() + 0.5D) * 0.5D;
        group.lastTick = now;
    }

    private static double horizontalDistance(double x1, double z1, double x2, double z2) {
        return Math.hypot(x1 - x2, z1 - z2);
    }

    private static boolean tooCloseToWerewolf(ServerLevel level, double x, double z) {
        int minDistSq = PACK_MIN_SPACING * PACK_MIN_SPACING;
        for (var other : level.getEntities(EndReverie.WEREWOLF.get(), e -> e.isAlive())) {
            double dx = other.getX() - x;
            double dz = other.getZ() - z;
            if (dx * dx + dz * dz < minDistSq) return true;
        }
        return false;
    }

    /** 在原始落点附近螺旋外扩采样，找一个远离城堡、同群系、可站立且与其他狼人足够远的落点 */
    private static BlockPos findSpacedPosition(ServerLevel level, BlockPos origin) {
        for (int tries = 0; tries < MAX_RELOCATE_TRIES; tries++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double radius = RELOCATE_MIN_RADIUS
                + level.random.nextDouble() * (RELOCATE_MAX_RADIUS - RELOCATE_MIN_RADIUS);
            int x = origin.getX() + (int) Math.round(Math.cos(angle) * radius);
            int z = origin.getZ() + (int) Math.round(Math.sin(angle) * radius);
            if (CainCastleRegistry.distanceToNearestCastle(level, x, z) < CASTLE_MIN_DISTANCE) continue;
            if (!level.hasChunk(x >> 4, z >> 4)) continue;

            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y <= level.getMinY() + 1 || y >= level.getMaxY() - 4) continue;
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getBiome(pos).is(CainGraveyard.BIOME_KEY)) continue;
            if (!level.getBlockState(pos.below()).isSolid()) continue;
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
            if (tooCloseToWerewolf(level, x + 0.5D, z + 0.5D)) continue;
            if (!Monster.checkMonsterSpawnRules(
                    EndReverie.WEREWOLF.get(), level, EntitySpawnReason.NATURAL, pos, level.random)) continue;
            return pos;
        }
        return null;
    }
}
