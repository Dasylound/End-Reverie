package io.github.dasylound.end_reverie;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.EnumSet;

/**
 * 绯菌与幕对末影类生物的影响、以及绯菌岩的死亡蔓延：
 * - 附近有非末影生物死亡时，绯菌岩向相邻表层末地石蔓延（规模比幽匿小）；
 * - 末影类生物远离绯菌（参考苦力怕远离猫：6 格、1.2 速度）；
 * - 睡菌与幕不恐吓末影类生物，反而有小概率吸引它们来到附近；
 * - 绯菌与睡菌均不加 minecraft:enderman_holdable 标签，末影人不能搬起。
 */
public final class FungusEvents {
    private static final int FLEE_RADIUS = 6;
    private static final double FLEE_SPEED = 1.2D;
    private static final int ATTRACT_RADIUS = 16;

    private FungusEvents() {}

    private static boolean isEndermanLike(Entity entity) {
        return entity instanceof EnderMan;
    }

    /** 非末影生物死亡时，周围绯菌岩小幅蔓延；附近有厚绯菌岩时厚绯菌岩向绯菌岩扩散。 */
    public static void onLivingDeath(LivingDeathEvent event) {
        if (isEndermanLike(event.getEntity())) return;
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        spreadIfNearbyFungus(level, event.getEntity().blockPosition());
    }

    /** 绯菌或绯菌岩被破坏时也会触发扩散。 */
    public static void onFungusBroken(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (event.getLevel().isClientSide()) return;
        BlockState state = event.getState();
        if (!state.is(EndReverie.CRIMSON_FUNGUS_BLOCK.get())
            && !state.is(EndReverie.SLEEPING_FUNGUS_BLOCK.get())
            && !CrimsonFungusStoneBlock.isFungusGround(state)) return;
        if (event.getLevel() instanceof ServerLevel level) {
            spreadIfNearbyFungus(level, event.getPos());
        }
    }

    private static void spreadIfNearbyFungus(ServerLevel level, BlockPos center) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        boolean hasFungusStone = false;
        boolean thickNearby = false;
        for (int dx = -3; dx <= 3 && !hasFungusStone; dx++) {
            for (int dz = -3; dz <= 3 && !hasFungusStone; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState bs = level.getBlockState(cursor);
                    if (bs.is(EndReverie.THICK_CRIMSON_FUNGUS_STONE_BLOCK.get())) thickNearby = true;
                    if (CrimsonFungusStoneBlock.isFungusGround(bs)) hasFungusStone = true;
                }
            }
        }
        if (!hasFungusStone) return;
        int spread = 0;
        for (int attempt = 0; attempt < 12 && spread < 3; attempt++) {
            int dx = level.random.nextInt(5) - 2;
            int dz = level.random.nextInt(5) - 2;
            int y = center.getY() + level.random.nextInt(3) - 1;
            cursor.set(center.getX() + dx, y, center.getZ() + dz);
            BlockState state = level.getBlockState(cursor);
            // 厚绯菌岩向相邻绯菌岩扩散（升级为厚绯菌岩）
            if (thickNearby && state.is(EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get())
                && hasGroundNeighbor(level, cursor, EndReverie.THICK_CRIMSON_FUNGUS_STONE_BLOCK.get())) {
                level.setBlock(cursor, EndReverie.THICK_CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState(), 3);
                spread++;
                continue;
            }
            if (!state.is(Blocks.END_STONE) || !level.isEmptyBlock(cursor.above())) continue;
            if (!hasGroundNeighbor(level, cursor, null)) continue;
            level.setBlock(cursor, (thickNearby && level.random.nextFloat() < 0.35F)
                ? EndReverie.THICK_CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState()
                : EndReverie.CRIMSON_FUNGUS_STONE_BLOCK.get().defaultBlockState(), 3);
            if (level.random.nextFloat() < 0.05F) {
                level.setBlock(cursor.above(), EndReverie.CRIMSON_FUNGUS_BLOCK.get().defaultBlockState(), 3);
            }
            spread++;
        }
    }

    private static boolean hasGroundNeighbor(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.Block required) {
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                if (ox == 0 && oz == 0) continue;
                BlockState bs = level.getBlockState(pos.offset(ox, 0, oz));
                if (required != null ? bs.is(required) : CrimsonFungusStoneBlock.isFungusGround(bs)) return true;
            }
        }
        return false;
    }

    /** 绯菌与睡菌采集较慢，适宜工具是剑。 */
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        BlockState state = event.getState();
        if (!state.is(EndReverie.CRIMSON_FUNGUS_BLOCK.get())
            && !state.is(EndReverie.SLEEPING_FUNGUS_BLOCK.get())) return;
        boolean sword = event.getEntity().getMainHandItem().is(ItemTags.SWORDS);
        event.setNewSpeed(event.getOriginalSpeed() * (sword ? 2.0F : 0.35F));
    }

    /** 给末影类生物挂上「避绯菌 / 被睡菌与幕吸引」目标，优先级低于原版近战攻击，被激怒时可无视。 */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof EnderMan enderman) {
            enderman.goalSelector.removeAllGoals(g -> g instanceof FungusReactionGoal);
            enderman.goalSelector.addGoal(3, new FungusReactionGoal(enderman));
        }
    }

    /**
     * 弱排斥：只在附近确有绯菌（逃离）或睡菌/幕（小概率吸引）时才启用，
     * 且有仇恨目标时直接让位，不压制原版漫游/攻击行为。
     */
    private static final class FungusReactionGoal extends Goal {
        private final PathfinderMob mob;
        private BlockPos fleeFrom;
        private BlockPos attractTo;
        private int nextScanTick;

        private FungusReactionGoal(PathfinderMob mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (mob.level().isClientSide() || mob.getTarget() != null || mob.tickCount < nextScanTick) return false;
            nextScanTick = mob.tickCount + 10;
            fleeFrom = findNearbyFungus();
            // 睡菌与幕不恐吓，小概率吸引末影类生物来到附近
            attractTo = fleeFrom == null && mob.level().random.nextInt(20) == 0 ? findAttraction() : null;
            return fleeFrom != null || attractTo != null;
        }

        @Override
        public boolean canContinueToUse() {
            return mob.getTarget() == null
                && (fleeFrom != null || attractTo != null) && mob.getNavigation().isInProgress();
        }

        @Override
        public void start() {
            if (fleeFrom != null) {
                BlockPos pos = mob.blockPosition();
                // 参考苦力怕远离猫：以远离方向 6 格外为目标点，速度 1.2
                double dx = pos.getX() - fleeFrom.getX();
                double dz = pos.getZ() - fleeFrom.getZ();
                if (dx * dx + dz * dz < 0.01D) dx = 1.0D;
                double len = Math.sqrt(dx * dx + dz * dz);
                double tx = pos.getX() + dx / len * FLEE_RADIUS;
                double tz = pos.getZ() + dz / len * FLEE_RADIUS;
                mob.getNavigation().moveTo(tx, pos.getY(), tz, FLEE_SPEED);
            } else if (attractTo != null) {
                mob.getNavigation().moveTo(attractTo.getX() + 0.5D, attractTo.getY(), attractTo.getZ() + 0.5D, 1.0D);
            }
        }

        @Override
        public void stop() {
            fleeFrom = null;
            attractTo = null;
            mob.getNavigation().stop();
        }

        private BlockPos findNearbyFungus() {
            BlockPos pos = mob.blockPosition();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = -FLEE_RADIUS; dx <= FLEE_RADIUS; dx++) {
                for (int dz = -FLEE_RADIUS; dz <= FLEE_RADIUS; dz++) {
                    for (int dy = -2; dy <= 2; dy++) {
                        cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                        if (mob.level().getBlockState(cursor).is(EndReverie.CRIMSON_FUNGUS_BLOCK.get())) {
                            return cursor.immutable();
                        }
                    }
                }
            }
            return null;
        }

        private BlockPos findAttraction() {
            BlockPos pos = mob.blockPosition();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = -ATTRACT_RADIUS; dx <= ATTRACT_RADIUS; dx += 2) {
                for (int dz = -ATTRACT_RADIUS; dz <= ATTRACT_RADIUS; dz += 2) {
                    for (int dy = -3; dy <= 3; dy++) {
                        cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                        if (mob.level().getBlockState(cursor).is(EndReverie.SLEEPING_FUNGUS_BLOCK.get())
                            || mob.level().getFluidState(cursor).getType().isSame(EndReverie.MO_SOURCE.get())) {
                            return cursor.immutable();
                        }
                    }
                }
            }
            return null;
        }
    }
}
